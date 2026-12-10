package com.query.ai.rowscope;

/**
 * 行级权限解析。
 *
 * <p>不同业务的权限模型不同：演示库按工厂，MES 可能按工厂/组织/租户。
 * 业务层实现此接口，执行器只拿最终的 scope 值，不负责解释权限模型。</p>
 */
public interface RowScopeProvider {

    /**
     * 解析当前用户在指定数据源上的工厂 id，逗号分隔。
     *
     * @param username       当前用户
     * @param datasourceCode 数据源编码
     * @return 工厂 id 字符串；空字符串表示无授权，RLS 会返回 0 行
     */
    String resolveFactoryScope(String username, String datasourceCode);
}
