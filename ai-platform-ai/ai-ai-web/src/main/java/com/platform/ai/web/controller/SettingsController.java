package com.platform.ai.web.controller;

import com.platform.ai.core.security.AiAdminGuard;
import com.platform.ai.core.service.ProviderService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 模型供应商设置接口：读取、保存和测试连接。
 *
 * <p>设置页只维护一个默认供应商和一个默认模型，密钥不回显。</p>
 */
@RestController
@RequestMapping("/api/settings")
public class SettingsController {

    private final ProviderService providerService;
    private final AiAdminGuard adminGuard;

    public SettingsController(ProviderService providerService, AiAdminGuard adminGuard) {
        this.providerService = providerService;
        this.adminGuard = adminGuard;
    }

    @GetMapping("/provider")
    public Map<String, Object> provider() {
        adminGuard.requireAdministrator();
        return providerService.view();
    }

    @PostMapping("/provider")
    public Map<String, Object> save(@RequestBody ProviderRequest request) {
        adminGuard.requireAdministrator();
        providerService.save(request.providerName(), request.apiType(), request.baseUrl(),
                request.apiKey(), request.model(), request.maxOutputTokens());
        return Map.of("ok", true);
    }

    /**
     * 用当前表单值测试模型连通性，不保存配置。
     */
    @PostMapping("/provider/test")
    public Map<String, Object> test(@RequestBody ProviderRequest request) {
        adminGuard.requireAdministrator();
        try {
            var result = providerService.test(request.providerName(), request.apiType(),
                    request.baseUrl(), request.apiKey(), request.model(), request.maxOutputTokens());
            return Map.of(
                    "ok", result.ok(),
                    "latencyMs", result.latencyMs(),
                    "reply", result.reply(),
                    "model", result.model());
        } catch (Exception exception) {
            String message = exception.getMessage();
            return Map.of(
                    "ok", false,
                    "error", message == null || message.isBlank() ? "连接失败，请检查接口地址、密钥和模型" : message);
        }
    }

    public record ProviderRequest(String providerName, String apiType, String baseUrl,
                                  String apiKey, String model, Integer maxOutputTokens) {
    }
}
