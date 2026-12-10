package com.query.ai.catalog;

/**
 * 目录同步结果。
 *
 * @param tables  同步的表数量
 * @param columns 同步的列数量
 */
public record CatalogSyncResult(int tables, int columns) {
}
