package com.platform.ai.web.controller;

import com.platform.ai.api.model.Citation;
import com.platform.ai.core.security.AiAdminGuard;
import com.platform.ai.core.service.KnowledgeService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * 知识库管理接口：上传、文档列表、删除、片段查看和检索测试。
 *
 * <p>学习版同步解析；上传成功后文档和片段已经同时入库。</p>
 */
@RestController
@RequestMapping("/api/knowledge")
public class KnowledgeController {

    private final KnowledgeService knowledgeService;
    private final AiAdminGuard adminGuard;

    public KnowledgeController(KnowledgeService knowledgeService, AiAdminGuard adminGuard) {
        this.knowledgeService = knowledgeService;
        this.adminGuard = adminGuard;
    }

    /**
     * 上传并同步解析文档；title 为空时用文件名作为标题。
     */
    @PostMapping("/upload")
    public Map<String, Object> upload(@RequestParam("file") MultipartFile file,
                                      @RequestParam(value = "title", required = false) String title)
            throws IOException {
        adminGuard.requireAdministrator();
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("请选择文件");
        }
        long documentId = knowledgeService.upload(title, file.getOriginalFilename(), file.getBytes());
        return Map.of("ok", true, "documentId", documentId);
    }

    /**
     * 文档列表，附带每个文档的片段数量。
     */
    @GetMapping("/documents")
    public List<Map<String, Object>> documents() {
        return knowledgeService.listDocuments();
    }

    @DeleteMapping("/documents/{id}")
    public Map<String, Object> delete(@PathVariable long id) {
        adminGuard.requireAdministrator();
        knowledgeService.deleteDocument(id);
        return Map.of("ok", true);
    }

    /**
     * 查看某个文档切出来的片段，便于对比解析和检索效果。
     */
    @GetMapping("/documents/{id}/chunks")
    public List<Map<String, Object>> chunks(@PathVariable long id) {
        return knowledgeService.listChunks(id);
    }

    /**
     * 检索测试入口，不经过模型，方便观察分词和排序结果。
     */
    @PostMapping("/search")
    public List<Citation> search(@RequestBody SearchRequest request) {
        return knowledgeService.search(request.query(), 8);
    }

    public record SearchRequest(String query) {
    }
}
