package com.query.ai.rowscope;

import com.query.ai.error.QueryException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 演示库的工厂级 scope 解析。
 *
 * <p>从元数据库 aq_user_scope 读取授权，再用 aq_factory_scope 把工厂编码映射为
 * 查询库的工厂 id。映射不查查询库的工厂表，因为工厂表本身受 RLS 保护；
 * 在设置 scope 之前查它会被递归拒绝。</p>
 *
 * <p>每次请求实时解析，不缓存在登录态；无授权时返回空字符串，RLS 默认拒绝。</p>
 */
@Component
public class DemoFactoryScopeProvider implements RowScopeProvider {

    private final JdbcTemplate metadataJdbc;

    public DemoFactoryScopeProvider(JdbcTemplate metadataJdbc) {
        this.metadataJdbc = metadataJdbc;
    }

    @Override
    public String resolveFactoryScope(String username, String datasourceCode) {
        List<Map<String, Object>> scopes;
        try {
            scopes = metadataJdbc.queryForList("""
                    select s.scope_type, s.scope_value
                      from aq_user_scope s
                      join aq_datasource d on d.id = s.datasource_id
                     where s.username = ? and d.code = ? and d.enabled
                    """, username, datasourceCode);
        } catch (RuntimeException exception) {
            throw new QueryException("SCOPE_RESOLVE_FAILED", "scope",
                    "读取用户数据权限失败，已拒绝查询", false, exception);
        }
        if (scopes.isEmpty()) {
            return "";
        }
        boolean all = scopes.stream()
                .anyMatch(item -> "ALL".equals(String.valueOf(item.get("scope_type"))));
        try {
            if (all) {
                return metadataJdbc.queryForList("""
                                select f.factory_id
                                  from aq_factory_scope f
                                  join aq_datasource d on d.id = f.datasource_id
                                 where d.code = ? and d.enabled
                                 order by f.factory_id
                                """, Integer.class, datasourceCode)
                        .stream()
                        .map(String::valueOf)
                        .collect(Collectors.joining(","));
            }
            List<String> codes = scopes.stream()
                    .filter(item -> "FACTORY".equals(String.valueOf(item.get("scope_type"))))
                    .map(item -> item.get("scope_value"))
                    .filter(value -> value != null && !String.valueOf(value).isBlank())
                    .map(String::valueOf)
                    .toList();
            if (codes.isEmpty()) {
                return "";
            }
            String placeholders = codes.stream().map(item -> "?").collect(Collectors.joining(","));
            Object[] arguments = new Object[codes.size() + 1];
            arguments[0] = datasourceCode;
            for (int index = 0; index < codes.size(); index++) {
                arguments[index + 1] = codes.get(index);
            }
            List<Integer> ids = metadataJdbc.queryForList("""
                            select f.factory_id
                              from aq_factory_scope f
                              join aq_datasource d on d.id = f.datasource_id
                             where d.code = ? and d.enabled
                               and f.factory_code in (""" + placeholders + """
                            )
                             order by f.factory_id
                            """, Integer.class, arguments);
            return ids.stream().map(String::valueOf).collect(Collectors.joining(","));
        } catch (RuntimeException exception) {
            throw new QueryException("SCOPE_RESOLVE_FAILED", "scope",
                    "映射工厂权限失败，已拒绝查询", false, exception);
        }
    }
}
