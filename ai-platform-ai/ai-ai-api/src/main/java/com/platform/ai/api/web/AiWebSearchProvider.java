package com.platform.ai.api.web;

import java.util.List;

/**
 * 联网检索供应商 SPI。
 *
 * <p>框架不绑定具体搜索服务；业务仓或 Starter 提供实现即可，例如博查、Tavily、Serper。
 * 实现必须设置连接和读取超时，并只返回搜索结果摘要，不在框架内抓取任意网页。</p>
 */
public interface AiWebSearchProvider {

    String code();

    List<WebSearchResult> search(WebSearchRequest request);
}
