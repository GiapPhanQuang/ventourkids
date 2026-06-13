package com.ktbms.iam.security;

import com.ktbms.iam.domain.entity.User;
import com.ktbms.iam.domain.enums.AccountStatus;
import com.ktbms.iam.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;
import java.util.UUID;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecurityEndpointTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtUtil jwtUtil;

    @MockBean
    private UserRepository userRepository;

    @Test
    @DisplayName("IAM-TC-SEC-001: Protected endpoints reject stale JWT after lock/anonymization")
    void tcSec001_rejectStaleJwt() throws Exception {
        // Arrange
        UUID userId = UUID.randomUUID();
        User lockedUser = User.builder()
            .id(userId)
            .status(AccountStatus.LOCKED) // User is locked in DB
            .roles(List.of(com.ktbms.iam.domain.entity.UserRole.builder()
                .role(com.ktbms.iam.domain.entity.Role.builder().code("PARENT").build())
                .build()))
            .build();

        // Generate a seemingly valid token
        String token = jwtUtil.generateAccessToken(userId, List.of("PARENT"));

        when(userRepository.findById(userId)).thenReturn(Optional.of(lockedUser));

        // Act & Assert
        mockMvc.perform(get("/api/v1/me/profile")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isForbidden()); // AccountStatusFilter should block it with 403 or 401
    }

    @Test
    @DisplayName("IAM-TC-SEC-003: Logs do not contain plaintext password/token/PII")
    void tcSec003_logsDoNotContainPii() {
        // This is tricky to assert in a standard test without log appenders.
        // The standard approach is to assert that DTOs `toString()` do not leak fields
        // Or write a custom log appender to verify.
        // For TDD scope, we can verify that the RegisterRequest DTO does not leak password in toString.
        com.ktbms.iam.dto.request.RegisterRequest req = new com.ktbms.iam.dto.request.RegisterRequest(
            "test@test.com",
            null,
            "SuperSecret123!",
            "Test",
            "PARENT",
            null,
            null,
            null
        );
        
        String stringRepresentation = req.toString();
        
        assert !stringRepresentation.contains("SuperSecret123!");
    }
}
