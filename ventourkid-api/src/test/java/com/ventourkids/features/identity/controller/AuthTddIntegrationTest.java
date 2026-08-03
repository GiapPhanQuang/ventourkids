package com.ventourkids.features.identity.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ventourkids.features.identity.dto.AccountResponse;
import com.ventourkids.features.identity.dto.AuthTokensResponse;
import com.ventourkids.features.identity.dto.LoginRequest;
import com.ventourkids.features.identity.entity.AccountRole;
import com.ventourkids.features.identity.entity.AccountStatus;
import com.ventourkids.features.identity.service.AuthService;
import com.ventourkids.management.account.controller.AccountAdminController;
import com.ventourkids.management.account.service.AccountManagementService;
import com.ventourkids.security.AccountStatusFilter;
import com.ventourkids.security.jwt.JwtAuthenticationFilter;
import com.ventourkids.security.permission.AccountPermission;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Slice tests for auth login / session and admin lock endpoints.
 *
 * <p>Uses {@code @WebMvcTest} instead of full {@code @SpringBootTest} so CI does not need a live
 * Postgres URL ({@code spring.datasource.url}).
 */
@WebMvcTest(
        controllers = {AuthController.class, AccountAdminController.class},
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ASSIGNABLE_TYPE,
                classes = {JwtAuthenticationFilter.class, AccountStatusFilter.class}))
@AutoConfigureMockMvc
@Import(AuthTddIntegrationTest.TestSecurityConfig.class)
class AuthTddIntegrationTest {

    private static final String ADMIN_ID = "8ddb4a44-686b-4d22-a573-b007f97a4c41";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private AccountManagementService accountManagementService;

    @Test
    @DisplayName("TC-001: Login returns tokens for valid credentials")
    void testTc001_LoginSuccess() throws Exception {
        when(authService.login(any(LoginRequest.class), any()))
                .thenReturn(new AuthTokensResponse("access-token", "refresh-token", "Bearer", 3600L));

        mockMvc.perform(post("/api/v1/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "identifier": "0901234567",
                                  "password": "Password1!"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.accessToken").value("access-token"))
                .andExpect(jsonPath("$.data.refreshToken").value("refresh-token"))
                .andExpect(jsonPath("$.data.tokenType").value("Bearer"));

        verify(authService).login(any(LoginRequest.class), any());
    }

    @Test
    @DisplayName("TC-006: Unauthenticated session request is rejected")
    void testTc006_UnauthenticatedProtectedEndpoint() throws Exception {
        mockMvc.perform(get("/api/v1/auth/session"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("TC-LOCK-001: Admin with ACCOUNT_MANAGE can lock an account")
    void testTcLock001_AdminLocksAccountSuccessfully() throws Exception {
        UUID accountId = UUID.randomUUID();
        when(accountManagementService.lockAccount(eq(UUID.fromString(ADMIN_ID)), eq(accountId), eq("Policy violation")))
                .thenReturn(new AccountResponse(
                        accountId,
                        "0909999999",
                        "locked@example.com",
                        "Locked User",
                        List.of(AccountRole.PARENT),
                        AccountStatus.LOCKED
                ));

        mockMvc.perform(post("/api/v1/admin/accounts/{accountId}/lock", accountId)
                        .with(user(ADMIN_ID).authorities(
                                new SimpleGrantedAuthority(AccountPermission.ACCOUNT_MANAGE.authority())))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "reason": "Policy violation"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.accountId").value(accountId.toString()))
                .andExpect(jsonPath("$.data.status").value("LOCKED"));

        verify(accountManagementService).lockAccount(
                eq(UUID.fromString(ADMIN_ID)), eq(accountId), eq("Policy violation"));
    }

    @Test
    @DisplayName("TC-LOCK-002: Non-admin cannot lock an account")
    void testTcLock002_NonAdminCannotLockAccount() throws Exception {
        UUID accountId = UUID.randomUUID();

        mockMvc.perform(post("/api/v1/admin/accounts/{accountId}/lock", accountId)
                        .with(user(ADMIN_ID).authorities(
                                new SimpleGrantedAuthority(AccountPermission.PROFILE_READ.authority())))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "reason": "Should be forbidden"
                                }
                                """))
                .andExpect(status().isForbidden());
    }

    @TestConfiguration
    @EnableMethodSecurity
    static class TestSecurityConfig {

        @Bean
        SecurityFilterChain authTddSecurityFilterChain(HttpSecurity http) throws Exception {
            http.csrf(csrf -> csrf.disable())
                    .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                    .exceptionHandling(ex -> ex
                            .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                    .authorizeHttpRequests(auth -> auth
                            .requestMatchers("/api/v1/auth/login").permitAll()
                            .requestMatchers("/api/v1/auth/session").authenticated()
                            .requestMatchers("/api/v1/admin/accounts/**").authenticated()
                            .anyRequest().authenticated());
            return http.build();
        }
    }
}
