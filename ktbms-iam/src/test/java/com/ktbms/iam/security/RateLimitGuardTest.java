package com.ktbms.iam.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ktbms.iam.dto.request.LoginRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RateLimitGuardTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @DisplayName("IAM-TC-SEC-002: Login endpoint is rate limited (blocks brute force)")
    void tcSec002_rateLimitLogin() throws Exception {
        LoginRequest req = new LoginRequest(
            "brute@test.com",
            "Password123!",
            null,
            null,
            null,
            null
        );
        
        String json = objectMapper.writeValueAsString(req);

        // Application limit is 10 per minute
        for (int i = 0; i < 10; i++) {
            mockMvc.perform(post("/api/v1/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(json))
                // Might be 401 Unauthorized since user doesn't exist, which is fine, bucket still consumes tokens
                .andExpect(result -> {
                    int s = result.getResponse().getStatus();
                    assert s == 200 || s == 401; 
                });
        }

        // 11th request should be blocked with 429 Too Many Requests
        mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json))
            .andExpect(status().isTooManyRequests());
    }
}
