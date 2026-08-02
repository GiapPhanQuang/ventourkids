package com.ventourkids.features.identity;

import com.ventourkids.support.AbstractSpringBootIT;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integration test FULL-CONTEXT mẫu — chứng minh toàn bộ Spring context boot được trên
 * PostgreSQL + Redis (Testcontainers) và security filter chain hoạt động thật.
 *
 * <p>Chưa cần seed user: kiểm ranh giới bảo mật (endpoint bảo vệ chặn khi chưa đăng nhập).
 * Login-với-user-thật là bước sau (cần seed account).
 */
class AuthSecurityIT extends AbstractSpringBootIT {

    @Autowired
    private MockMvc mockMvc;

    @Test
        // IT-SEC-1 — context boot + endpoint bảo vệ chặn khi KHÔNG đăng nhập → 401
    void protectedSessionEndpointRequiresAuth() throws Exception {
        mockMvc.perform(get("/api/v1/auth/session"))
                .andExpect(status().isUnauthorized());
    }

    @Test
        // IT-SEC-2 — endpoint login là public: KHÔNG bị 401 (đi vào controller, sai body → 4xx nghiệp vụ)
    void loginEndpointIsPublic() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType("application/json")
                        .content("{}"))
                .andExpect(result -> {
                    int s = result.getResponse().getStatus();
                    if (s == 401) {
                        throw new AssertionError("login phải public, không được trả 401; nhận " + s);
                    }
                });
    }
}
