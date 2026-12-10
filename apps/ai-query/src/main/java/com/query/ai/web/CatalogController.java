package com.query.ai.web;

import com.platform.ai.api.AiCurrentUserProvider;
import com.query.ai.catalog.CatalogService;
import com.query.ai.catalog.CatalogSyncResult;
import com.query.ai.catalog.CatalogView;
import com.query.ai.error.QueryException;
import com.query.ai.linking.LinkResult;
import com.query.ai.linking.SchemaLinker;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 目录、语义层与 Schema Linking 接口。
 */
@RestController
@RequestMapping("/api/query")
public class CatalogController {

    private final CatalogService catalogService;

    private final SchemaLinker schemaLinker;

    private final AiCurrentUserProvider currentUserProvider;

    public CatalogController(CatalogService catalogService, SchemaLinker schemaLinker,
                             AiCurrentUserProvider currentUserProvider) {
        this.catalogService = catalogService;
        this.schemaLinker = schemaLinker;
        this.currentUserProvider = currentUserProvider;
    }

    /**
     * 同步查询库的表/列元数据，仅管理员可用。
     */
    @PostMapping("/catalog/sync")
    public CatalogSyncResult sync(@RequestBody DatasourceRequest request) {
        if (!currentUserProvider.isAdministrator()) {
            throw new QueryException("FORBIDDEN", "auth", "仅管理员可同步目录");
        }
        return catalogService.sync(request.datasourceCode());
    }

    /**
     * 查看当前目录；keyword 可选。
     */
    @GetMapping("/catalog")
    public CatalogView catalog(@RequestParam String datasourceCode,
                               @RequestParam(required = false) String keyword) {
        if (!currentUserProvider.isAdministrator()) {
            throw new QueryException("FORBIDDEN", "auth", "仅管理员可浏览完整目录");
        }
        return catalogService.filter(catalogService.load(datasourceCode), keyword);
    }

    /**
     * 只做 Schema Linking，不生成 SQL；用于学习和测试。
     */
    @PostMapping("/link")
    public LinkResult link(@RequestBody LinkRequest request) {
        if (!currentUserProvider.isAdministrator()) {
            throw new QueryException("FORBIDDEN", "auth", "仅管理员可查看完整 Schema Linking 结果");
        }
        return schemaLinker.link(request.datasourceCode(), request.question());
    }

    public record DatasourceRequest(String datasourceCode) {
    }

    public record LinkRequest(String datasourceCode, String question) {
    }
}
