package com.platform.ai.core.web;

import java.util.regex.Pattern;

/**
 * 外发检索词脱敏。
 *
 * <p>联网搜索会把检索词发给第三方服务，手机号、邮箱、身份证等个人标识先替换为占位符，
 * 避免业务数据被无意带出。只做确定性规则，不替代业务侧的数据分级。</p>
 */
final class WebSearchQuerySanitizer {

    private static final int MAX_QUERY_LENGTH = 200;

    private static final Pattern EMAIL =
            Pattern.compile("[\\w.+-]+@[\\w.-]+\\.[a-zA-Z]{2,}");
    private static final Pattern PHONE =
            Pattern.compile("(?<!\\d)1[3-9]\\d{9}(?!\\d)");
    private static final Pattern ID_CARD =
            Pattern.compile("(?<!\\d)\\d{17}[\\dXx](?!\\d)");

    private WebSearchQuerySanitizer() {
    }

    static String sanitize(String query) {
        String value = query == null ? "" : query.trim();
        value = EMAIL.matcher(value).replaceAll("[邮箱]");
        value = PHONE.matcher(value).replaceAll("[手机号]");
        value = ID_CARD.matcher(value).replaceAll("[身份证]");
        return value.length() <= MAX_QUERY_LENGTH ? value : value.substring(0, MAX_QUERY_LENGTH);
    }
}
