package com.ventourkids.features.identity;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.entity.AccountStatus;
import com.ventourkids.features.identity.repository.AccountRepository;
import com.ventourkids.support.AbstractSpringBootIT;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integration test FULL-CONTEXT tầng cao nhất: luồng đăng nhập thật đi qua
 * HTTP → security → AuthService → DB (Postgres) + rate-limit/refresh-token (Redis),
 * tất cả trên Testcontainers.
 *
 * <p>Seed account bằng repository + {@link PasswordEncoder} thật (thay vì @Sql với hash cứng).
 * {@code @Transactional} ở base rollback account sau mỗi test. Login KHÔNG gửi SMS nên không cần mock.
 */
class AuthLoginIT extends AbstractSpringBootIT {

    private static final String EMAIL = "it-login@example.test";
    private static final String PASSWORD = "Password@123";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private AccountRepository accountRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private ObjectMapper objectMapper;

    private void seedActiveAccount() {
        Account account = new Account();
        account.setEmail(EMAIL);
        account.setPasswordHash(passwordEncoder.encode(PASSWORD));
        account.setFullName("IT Login User");
        account.setStatus(AccountStatus.ACTIVE);
        // authProvider=LOCAL, mustChangePassword=false, id/createdAt/updatedAt do @PrePersist/default
        accountRepository.saveAndFlush(account);
    }

    private String json(Map<String, String> body) throws Exception {
        return objectMapper.writeValueAsString(body);
    }

    @Test
        // IT-AUTH-1 — login → session (Bearer) → refresh, đầy đủ qua DB + Redis thật
    void loginThenSessionThenRefresh() throws Exception {
        seedActiveAccount();

        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("identifier", EMAIL, "password", PASSWORD, "deviceId", "it-device"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.data.refreshToken").isNotEmpty())
                .andReturn();

        JsonNode data = objectMapper.readTree(loginResult.getResponse().getContentAsString()).path("data");
        String accessToken = data.path("accessToken").asText();
        String refreshToken = data.path("refreshToken").asText();

        // /session yêu cầu access token hợp lệ → 200 + trả session
        mockMvc.perform(get("/api/v1/auth/session")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").exists());

        // /refresh với refresh token → cấp access token mới
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("refreshToken", refreshToken))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty());
    }

    @Test
        // IT-AUTH-2 — sai mật khẩu → từ chối (không 5xx, là lỗi nghiệp vụ 4xx)
    void loginWithWrongPasswordIsRejected() throws Exception {
        seedActiveAccount();

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("identifier", EMAIL, "password", "WrongPass@1", "deviceId", "d"))))
                .andExpect(status().is4xxClientError());
    }

    @Test
        // IT-AUTH-3 — /session không có token → 401 (ranh giới bảo mật)
    void sessionWithoutTokenIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/v1/auth/session"))
                .andExpect(status().isUnauthorized());
    }
}
