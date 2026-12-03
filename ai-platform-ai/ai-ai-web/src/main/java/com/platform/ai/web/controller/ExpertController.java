package com.platform.ai.web.controller;

import com.platform.ai.api.model.Expert;
import com.platform.ai.core.security.AiAdminGuard;
import com.platform.ai.core.service.ExpertService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 专家配置接口：查询和修改默认专家的提示词。
 */
@RestController
@RequestMapping("/api/experts")
public class ExpertController {

    private final ExpertService expertService;
    private final AiAdminGuard adminGuard;

    public ExpertController(ExpertService expertService, AiAdminGuard adminGuard) {
        this.expertService = expertService;
        this.adminGuard = adminGuard;
    }

    @GetMapping
    public List<Expert> list() {
        adminGuard.requireAdministrator();
        return expertService.list();
    }

    @GetMapping("/{id}")
    public Expert get(@PathVariable long id) {
        adminGuard.requireAdministrator();
        return expertService.get(id);
    }

    @PostMapping("/{id}")
    public Map<String, Object> update(@PathVariable long id, @RequestBody UpdateRequest request) {
        adminGuard.requireAdministrator();
        expertService.update(id, request.name(), request.description(), request.systemPrompt(),
                request.providerCode(), request.modelName());
        return Map.of("ok", true);
    }

    public record UpdateRequest(String name, String description, String systemPrompt,
                                String providerCode, String modelName) {
    }
}
