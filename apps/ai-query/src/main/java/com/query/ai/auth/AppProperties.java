package com.query.ai.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * 演示应用的账号与 token 配置。
 *
 * <p>生产项目应替换为 Sa-Token / Spring Security / 统一认证；这里只保留
 * “登录拿 token、请求带 token、会话绑定用户和角色”的最小骨架。</p>
 */
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private List<Account> accounts = new ArrayList<>();

    private int tokenTtlHours = 12;

    public List<Account> getAccounts() {
        return accounts;
    }

    public void setAccounts(List<Account> accounts) {
        this.accounts = accounts;
    }

    public int getTokenTtlHours() {
        return tokenTtlHours;
    }

    public void setTokenTtlHours(int tokenTtlHours) {
        this.tokenTtlHours = tokenTtlHours;
    }

    /**
     * 固定演示账号。
     */
    public static class Account {

        private String username;

        private String password;

        private String role;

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

        public String getRole() {
            return role;
        }

        public void setRole(String role) {
            this.role = role;
        }
    }
}
