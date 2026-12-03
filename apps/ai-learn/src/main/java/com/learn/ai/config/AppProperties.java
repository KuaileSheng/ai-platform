package com.learn.ai.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * ai-learn 业务配置：演示账号、管理员账号与 token 有效期。
 *
 * <p>模型、知识库等通用配置已迁移到框架的 {@code ai.platform.*}。</p>
 */
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private final DemoUser demoUser = new DemoUser();
    private final AdminUser adminUser = new AdminUser();
    private int tokenTtlHours = 12;

    public DemoUser getDemoUser() {
        return demoUser;
    }

    public AdminUser getAdminUser() {
        return adminUser;
    }

    public int getTokenTtlHours() {
        return tokenTtlHours;
    }

    public void setTokenTtlHours(int tokenTtlHours) {
        this.tokenTtlHours = tokenTtlHours;
    }

    public static class DemoUser {
        private String username = "demo";
        private String password = "demo123";

        public String getUsername() {
            return username;
        }

        public void setUsername(String username) {
            this.username = username;
        }

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password;
        }
    }

    public static class AdminUser {
        private String username = "admin";
        private String password = "admin123";

        public String getUsername() {
            return username;
        }

        public void setUsername(String username) {
            this.username = username;
        }

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password;
        }
    }
}
