package com.query.ai.conversation;

import java.util.List;

/**
 * 上一轮取数的结构化上下文。
 *
 * <p>多轮只带“问题 + SQL + 表”这些可复用信息，不把结果行和历史全文塞回模型。</p>
 */
public record PreviousTurn(String question, String sql, String status, int rowCount,
                           List<String> tables) {
}
