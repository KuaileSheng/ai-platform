package com.query.ai.auth;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AuthServiceTest {

    private AppProperties properties() {
        AppProperties properties = new AppProperties();
        properties.setTokenTtlHours(1);
        properties.setAccounts(List.of(
                account("demo", "demo123", AuthService.ROLE_USER),
                account("admin", "admin123", AuthService.ROLE_ADMIN)));
        return properties;
    }

    private AppProperties.Account account(String username, String password, String role) {
        AppProperties.Account account = new AppProperties.Account();
        account.setUsername(username);
        account.setPassword(password);
        account.setRole(role);
        return account;
    }

    @Test
    void logsInAndAuthenticates() {
        AuthService service = new AuthService(properties());

        AuthService.LoginResult login = service.login("demo", "demo123").orElseThrow();

        assertThat(login.role()).isEqualTo(AuthService.ROLE_USER);
        assertThat(service.authenticate(login.token())).get()
                .extracting(AuthService.LoginUser::username).isEqualTo("demo");
    }

    @Test
    void rejectsWrongPasswordAndUnknownToken() {
        AuthService service = new AuthService(properties());

        assertThat(service.login("demo", "wrong")).isEmpty();
        assertThat(service.authenticate("not-a-token")).isEmpty();
    }

    @Test
    void logoutInvalidatesToken() {
        AuthService service = new AuthService(properties());
        AuthService.LoginResult login = service.login("admin", "admin123").orElseThrow();

        service.logout(login.token());

        assertThat(service.authenticate(login.token())).isEmpty();
    }

    @Test
    void failsFastOnInvalidConfiguration() {
        AppProperties properties = properties();
        properties.setTokenTtlHours(0);

        assertThatThrownBy(() -> new AuthService(properties))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("token-ttl-hours");

        AppProperties badRole = properties();
        badRole.getAccounts().getFirst().setRole("Admin");
        assertThatThrownBy(() -> new AuthService(badRole))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("USER");
    }
}
