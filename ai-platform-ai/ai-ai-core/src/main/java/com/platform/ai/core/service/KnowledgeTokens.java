package com.platform.ai.core.service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 中文检索词元切分。
 *
 * <p>不接向量库时，PostgreSQL 全文检索对中文几乎不可用，因为 default parser 不切中文。
 * 这里用确定性的“重叠二元词”切分：例如“新增组织” → 新增 / 增组 / 组织。
 * 索引和查询必须使用同一套切分，否则 tsquery 命不中 tsvector。</p>
 */
public final class KnowledgeTokens {

    private static final int MAX_QUERY_TOKENS = 32;
    private static final int MAX_INDEX_TOKENS = 6000;

    private static final Set<String> STOP_WORDS = Set.of(
            "请问", "如何", "怎么", "怎样", "什么", "哪些", "哪里", "是否", "可以", "需要",
            "我要", "我想", "帮我", "一下", "这个", "那个", "以及", "还是", "或者", "现在",
            "应该", "时候", "我们", "你们", "他们", "就是", "如果", "因为", "所以", "然后");

    private static final Map<String, List<String>> SYNONYMS = Map.ofEntries(
            Map.entry("新增", List.of("新建", "创建", "添加", "增加")),
            Map.entry("新建", List.of("新增", "创建", "添加")),
            Map.entry("创建", List.of("新增", "新建", "添加")),
            Map.entry("添加", List.of("新增", "新建", "创建")),
            Map.entry("维护", List.of("编辑", "修改", "更新")),
            Map.entry("编辑", List.of("修改", "维护", "更新")),
            Map.entry("修改", List.of("编辑", "维护", "更新")),
            Map.entry("删除", List.of("移除", "作废")),
            Map.entry("查询", List.of("查看", "搜索", "检索")),
            Map.entry("查看", List.of("查询", "浏览")),
            Map.entry("导入", List.of("上传")),
            Map.entry("导出", List.of("下载")));

    private KnowledgeTokens() {
    }

    /**
     * 生成片段索引词元；保留重复词以保留词频，供 ts_rank_cd 排序。
     */
    public static String indexTokens(String text) {
        return String.join(" ", split(text, MAX_INDEX_TOKENS));
    }

    /**
     * 用户问题本身的词元：只去停用词，不展开同义词。用于判断检索结果相关度。
     */
    public static List<String> coreTokens(String query) {
        LinkedHashSet<String> result = new LinkedHashSet<>();
        for (String token : split(query, MAX_INDEX_TOKENS)) {
            if (STOP_WORDS.contains(token)) {
                continue;
            }
            result.add(token);
            if (result.size() >= MAX_QUERY_TOKENS) {
                break;
            }
        }
        return result.stream().limit(MAX_QUERY_TOKENS).toList();
    }

    /**
     * 生成查询词元：去停用词、展开动作词同义词并去重，最多 32 个。
     */
    public static List<String> queryTokens(String query) {
        LinkedHashSet<String> result = new LinkedHashSet<>();
        for (String token : coreTokens(query)) {
            result.add(token);
            for (String synonym : SYNONYMS.getOrDefault(token, List.of())) {
                result.addAll(split(synonym, MAX_QUERY_TOKENS));
            }
            if (result.size() >= MAX_QUERY_TOKENS) {
                break;
            }
        }
        return result.stream().limit(MAX_QUERY_TOKENS).toList();
    }

    /**
     * 生成 to_tsquery 的 OR 表达式；没有可用词元时返回 null。
     */
    /**
     * 生成形如 {@code 新增 | 组织} 的 OR 表达式；没有可用词元时返回 null。
     */
    public static String tsQuery(String query) {
        List<String> tokens = queryTokens(query);
        return tokens.isEmpty() ? null : String.join(" | ", tokens);
    }

    private static List<String> split(String text, int max) {
        List<String> tokens = new ArrayList<>();
        if (text == null || text.isBlank() || max <= 0) {
            return tokens;
        }
        List<Integer> han = new ArrayList<>();
        StringBuilder latin = new StringBuilder();
        for (int index = 0; index < text.length(); ) {
            int codePoint = text.codePointAt(index);
            index += Character.charCount(codePoint);
            if (Character.UnicodeScript.of(codePoint) == Character.UnicodeScript.HAN) {
                appendLatin(tokens, latin, max);
                han.add(codePoint);
                continue;
            }
            appendHan(tokens, han, max);
            if (Character.isLetterOrDigit(codePoint)) {
                latin.appendCodePoint(Character.toLowerCase(codePoint));
            } else {
                appendLatin(tokens, latin, max);
            }
        }
        appendHan(tokens, han, max);
        appendLatin(tokens, latin, max);
        return tokens;
    }

    private static void appendHan(List<String> tokens, List<Integer> han, int max) {
        if (han.isEmpty()) {
            return;
        }
        if (han.size() == 1) {
            if (tokens.size() < max) {
                tokens.add(new String(new int[]{han.getFirst()}, 0, 1));
            }
        } else {
            for (int start = 0; start + 1 < han.size() && tokens.size() < max; start++) {
                tokens.add(new String(new int[]{han.get(start), han.get(start + 1)}, 0, 2));
            }
        }
        han.clear();
    }

    private static void appendLatin(List<String> tokens, StringBuilder latin, int max) {
        if (latin.length() >= 2 && tokens.size() < max) {
            tokens.add(latin.toString());
        }
        latin.setLength(0);
    }
}
