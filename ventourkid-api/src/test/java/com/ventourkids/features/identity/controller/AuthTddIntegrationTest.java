package com.ventourkids.features.identity.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.identity.dto.LoginRequest;
import com.ventourkids.features.identity.dto.AccountStatusChangeRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * RED GATE TDD Tests for Authentication & RBAC.
 * Covers AUTH-001, AUTH-002, AUTH-003.
 * These tests MUST fail against the Red Phase stub.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class AuthTddIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    // AUTH-TC-001 — Login success
    @Test
    void testTc001_LoginSuccess() throws Exception {
        LoginRequest req = new LoginRequest("test@ventourkids.com", "dummy_password_not_real", null);
        try {
            mockMvc.perform(post("/api/v1/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.accessToken").exists());
            // Expected to fail against stub throwing UnsupportedOperationException
        } catch (Exception ex) {
            assertTrue(ex.getCause() instanceof UnsupportedOperationException);
            throw ex; // Let the test fail for Red Gate
        }
    }

    // AUTH-TC-006 — Unauthenticated request to protected endpoint returns 401
    @Test
    void testTc006_UnauthenticatedProtectedEndpoint() throws Exception {
        mockMvc.perform(get("/api/v1/auth/session"))
               .andExpect(status().isUnauthorized());
    }

    // AUTH-TC-LOCK-001 — Admin locks account successfully (AUTH-003)
    @Test
    @WithMockUser(username = "00000000-0000-0000-0000-000000000001", roles = {"ADMIN"})
    void testTcLock001_AdminLocksAccountSuccessfully() throws Exception {
        UUID targetId = UUID.randomUUID();
        AccountStatusChangeRequest req = new AccountStatusChangeRequest("policy violation");
        
        try {
            mockMvc.perform(post("/api/v1/admin/accounts/" + targetId + "/lock")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.status").value("LOCKED"));
        } catch (Exception ex) {
            assertTrue(ex.getCause() instanceof UnsupportedOperationException);
            throw ex; // Red gate failure
        }
    }

    // AUTH-TC-LOCK-002 — Non-admin cannot lock account (AUTH-003)
    @Test
    @WithMockUser(username = "00000000-0000-0000-0000-000000000002", roles = {"PARENT"})
    void testTcLock002_NonAdminCannotLockAccount() throws Exception {
        UUID targetId = UUID.randomUUID();
        AccountStatusChangeRequest req = new AccountStatusChangeRequest("policy violation");
        
        mockMvc.perform(post("/api/v1/admin/accounts/" + targetId + "/lock")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());
    }
}
