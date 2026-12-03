package com.platform.ai.core.service;

import com.platform.ai.api.model.Citation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 知识库：上传、切段入库、全文检索、引用回查。
 *
 * <p>学习版使用 PostgreSQL 全文检索，不接向量库；检索授权只按默认知识库过滤，
 * 生产版还会按专家绑定、租户、文档版本和发布状态过滤。</p>
 */
@Service
public class KnowledgeService {

    private static final Logger log = LoggerFactory.getLogger(KnowledgeService.class);

    private final JdbcTemplate jdbc;
    private final KnowledgeParser parser;

    public KnowledgeService(JdbcTemplate jdbc, KnowledgeParser parser) {
        this.jdbc = jdbc;
        this.parser = parser;
    }

    /**
     * 解析文档并写入文档 + 片段。
     *
     * <p>文档和片段在同一事务中提交，避免出现“有文档但没有可检索片段”的中间状态。
     * 学习版是同步解析；生产版会拆成版本、任务、租约和异步线程池。</p>
     *
     * @return 文档主键
     */
    public long upload(String title, String fileName, byte[] bytes) {
        return upload(null, title, fileName, bytes);
    }

    @Transactional
    public long upload(Long baseId, String title, String fileName, byte[] bytes) {
        List<KnowledgeParser.ParsedChunk> chunks = parser.parse(bytes, fileName);
        long resolvedBaseId = baseId == null ? defaultBaseId() : requireBase(baseId);
        String safeTitle = blankToDefault(title, fileName);
        if (safeTitle.length() > 255) {
            safeTitle = safeTitle.substring(0, 255);
        }
        Long documentId = jdbc.queryForObject("""
                        insert into ai_knowledge_document (base_id, title, file_name)
                        values (?, ?, ?) returning id
                        """, Long.class,
                resolvedBaseId, safeTitle, fileName);
        int chunkNo = 0;
        for (KnowledgeParser.ParsedChunk chunk : chunks) {
            String searchText = safeTitle + "\n" + chunk.sectionPath() + "\n" + chunk.content();
            jdbc.update("""
                            insert into ai_knowledge_chunk
                                (document_id, chunk_no, section_path, content, search_text, search_tokens)
                            values (?, ?, ?, ?, ?, ?)
                            """,
                    documentId, ++chunkNo, chunk.sectionPath(), chunk.content(),
                    searchText, KnowledgeTokens.indexTokens(searchText));
        }
        return documentId;
    }

    public List<Map<String, Object>> listBases() {
        return jdbc.queryForList("""
                select b.id, b.name, b.default_flag,
                       (select count(*) from ai_knowledge_document d
                         where d.base_id = b.id and d.status = 1) as document_count
                from ai_knowledge_base b
                order by b.default_flag desc, b.id
                """);
    }

    @Transactional
    public long createBase(String name) {
        String safeName = blankToDefault(name, "");
        if (safeName.isEmpty()) {
            throw new IllegalArgumentException("知识库名称不能为空");
        }
        Integer exists = jdbc.queryForObject(
                "select count(*) from ai_knowledge_base where name = ?", Integer.class, safeName);
        if (exists != null && exists > 0) {
            throw new IllegalArgumentException("知识库名称已存在：" + safeName);
        }
        Long id = jdbc.queryForObject(
                "insert into ai_knowledge_base (name, default_flag) values (?, false) returning id",
                Long.class, safeName);
        return id == null ? 0L : id;
    }

    public List<Map<String, Object>> listDocuments() {
        return listDocuments(null);
    }

    public List<Map<String, Object>> listDocuments(Long baseId) {
        String sql = """
                select d.id, d.base_id, d.title, d.file_name, d.created_at,
                       (select count(*) from ai_knowledge_chunk c where c.document_id = d.id) as chunk_count
                from ai_knowledge_document d
                where d.status = 1
                """;
        if (baseId == null) {
            return jdbc.queryForList(sql + " order by d.id desc");
        }
        return jdbc.queryForList(sql + " and d.base_id = ? order by d.id desc", baseId);
    }

    public void deleteDocument(long id) {
        jdbc.update("delete from ai_knowledge_document where id = ?", id);
    }

    public List<Map<String, Object>> listChunks(long documentId) {
        return jdbc.queryForList("""
                select id, chunk_no, section_path, content
                from ai_knowledge_chunk where document_id = ? order by chunk_no
                """, documentId);
    }

    /**
     * 检索默认知识库，返回带 K 编号的引用。
     *
     * <p>召回同时使用词元匹配（to_tsquery）和字面匹配（ILIKE），
     * 前者擅长中文二元词，后者兜底历史片段或分词不一致的情况。</p>
     *
     * @param query 用户问题或关键词
     * @param limit 最多返回条数，内部限制在 8 条以内
     */
    public List<Citation> search(String query, int limit) {
        return search(query, null, limit);
    }

    public List<Citation> search(String query, Long baseId, int limit) {
        String tsQuery = KnowledgeTokens.tsQuery(query);
        if (tsQuery == null || tsQuery.isBlank()) {
            return List.of();
        }
        String like = "%" + escapeLike(query.trim()) + "%";
        String baseFilter = baseId == null ? "" : " and d.base_id = ? ";
        String sql = """
                        select c.id, c.document_id, d.title, c.section_path, c.content
                        from ai_knowledge_chunk c
                        join ai_knowledge_document d on d.id = c.document_id and d.status = 1
                        where (to_tsvector('simple', c.search_tokens) @@ to_tsquery('simple', ?)
                           or c.search_text ilike ? escape '!')
                        """ + baseFilter + """
                        order by ts_rank_cd(to_tsvector('simple', c.search_tokens), to_tsquery('simple', ?)) desc,
                                 c.id
                        limit ?
                        """;
        List<Object> args = new ArrayList<>();
        args.add(tsQuery);
        args.add(like);
        if (baseId != null) {
            args.add(baseId);
        }
        args.add(tsQuery);
        args.add(Math.max(1, Math.min(limit, 8)));
        List<Citation> citations = jdbc.query(sql,
                (rs, rowNum) -> new Citation("K" + rs.getLong("id"), rs.getLong("id"),
                        rs.getLong("document_id"), rs.getString("title"),
                        rs.getString("section_path"), rs.getString("content")),
                args.toArray());
        log.info("知识检索 query={} baseId={} tsQuery={} 命中={} 引用={}",
                query, baseId, tsQuery, citations.size(), citations.stream().map(Citation::id).toList());
        return citations;
    }

    /**
     * 按片段 ID 批量回查引用；文档已删除或状态不可用时不会返回。
     */
    public List<Citation> findByIds(List<Long> chunkIds) {
        if (chunkIds == null || chunkIds.isEmpty()) {
            return List.of();
        }
        String placeholders = String.join(",", Collections.nCopies(chunkIds.size(), "?"));
        return jdbc.query("""
                        select c.id, c.document_id, d.title, c.section_path, c.content
                        from ai_knowledge_chunk c
                        join ai_knowledge_document d on d.id = c.document_id and d.status = 1
                        where c.id in (%s)
                        """.formatted(placeholders),
                (rs, rowNum) -> new Citation("K" + rs.getLong("id"), rs.getLong("id"),
                        rs.getLong("document_id"), rs.getString("title"),
                        rs.getString("section_path"), rs.getString("content")),
                chunkIds.toArray());
    }

    public long requireBase(long baseId) {
        Integer exists = jdbc.queryForObject(
                "select count(*) from ai_knowledge_base where id = ?", Integer.class, baseId);
        if (exists == null || exists == 0) {
            throw new IllegalArgumentException("知识库不存在：" + baseId);
        }
        return baseId;
    }

    public long defaultBaseId() {
        List<Long> ids = jdbc.queryForList(
                "select id from ai_knowledge_base order by default_flag desc, id limit 1", Long.class);
        if (ids.isEmpty()) {
            throw new IllegalStateException("默认知识库不存在，请检查数据库初始化");
        }
        return ids.getFirst();
    }

    private static String escapeLike(String value) {
        return value.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    private static String blankToDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }
}
