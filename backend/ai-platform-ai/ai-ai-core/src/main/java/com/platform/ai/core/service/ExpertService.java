package com.platform.ai.core.service;

import com.platform.ai.api.model.Expert;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 专家配置的读取与修改。
 *
 * <p>学习项目只保留一个内置默认专家，不提供新增/删除；页面可修改名称、说明和
 * 系统提示词。生产版还需要维护专家与技能、工具、知识库的多对多关系。</p>
 */
@Service
public class ExpertService {

    private final JdbcTemplate jdbc;

    public ExpertService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 取内置默认专家；数据库初始化缺失时直接失败，避免静默使用空提示词。
     */
    public Expert getDefault() {
        List<Expert> experts = jdbc.query("""
                        select id, expert_code, expert_name, description, system_prompt,
                               provider_code, model_name, tool_access_mode, status
                        from ai_expert where expert_code = 'system.assistant' limit 1
                        """, this::map);
        if (experts.isEmpty()) {
            throw new IllegalStateException("默认专家 system.assistant 不存在，请检查数据库初始化");
        }
        return experts.getFirst();
    }

    /**
     * 按主键取专家并校验启用状态；停用专家不能被新请求使用。
     */
    public Expert get(long id) {
        List<Expert> experts = jdbc.query("""
                        select id, expert_code, expert_name, description, system_prompt,
                               provider_code, model_name, tool_access_mode, status
                        from ai_expert where id = ? limit 1
                        """, this::map, id);
        if (experts.isEmpty()) {
            throw new IllegalArgumentException("专家不存在：" + id);
        }
        Expert expert = experts.getFirst();
        if (expert.status() != 1) {
            throw new IllegalArgumentException("专家已停用：" + expert.name());
        }
        return expert;
    }

    public List<Expert> list() {
        return jdbc.query("""
                select id, expert_code, expert_name, description, system_prompt,
                       provider_code, model_name, tool_access_mode, status
                from ai_expert order by id
                """, this::map);
    }

    /**
     * 更新专家展示信息和提示词；空名称保持原值，provider/model 传空表示跟随默认供应商。
     */
    public void update(long id, String name, String description, String systemPrompt,
                       String providerCode, String modelName) {
        int updated = jdbc.update("""
                        update ai_expert
                        set expert_name = coalesce(nullif(?, ''), expert_name),
                            description = ?,
                            system_prompt = ?,
                            provider_code = nullif(?, ''),
                            model_name = nullif(?, '')
                        where id = ?
                        """, name, description, systemPrompt, providerCode, modelName, id);
        if (updated == 0) {
            throw new IllegalArgumentException("专家不存在：" + id);
        }
    }

    private Expert map(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
        return new Expert(rs.getLong("id"), rs.getString("expert_code"),
                rs.getString("expert_name"), rs.getString("description"),
                rs.getString("system_prompt"), rs.getString("provider_code"),
                rs.getString("model_name"), rs.getString("tool_access_mode"),
                rs.getInt("status"));
    }
}
