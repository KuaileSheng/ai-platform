package com.platform.ai.core.web;

import com.platform.ai.api.web.AiWebSearchProvider;
import com.platform.ai.api.web.WebSearchRequest;
import com.platform.ai.api.web.WebSearchResult;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

/**
 * 本地联调用的搜索供应商，不访问外网。
 *
 * <p>用于验证工具注册、权限过滤、引用收集和前端展示；生产环境应切换到真实供应商。</p>
 */
public class MockWebSearchProvider implements AiWebSearchProvider {

    @Override
    public String code() {
        return "mock";
    }

    @Override
    public List<WebSearchResult> search(WebSearchRequest request) {
        String encoded = URLEncoder.encode(request.query(), StandardCharsets.UTF_8);
        return List.of(
                new WebSearchResult(
                        "模拟搜索结果：" + request.query(),
                        "https://example.com/mock/search?q=" + encoded,
                        "这是本地 mock 联网搜索返回的摘要，用于验证工具调用和引用展示。",
                        Instant.now(), "example.com"),
                new WebSearchResult(
                        "模拟参考页面",
                        "https://example.com/mock/reference?q=" + encoded,
                        "第二条模拟结果，页面内容不代表真实信息。",
                        Instant.now(), "example.com"));
    }
}
