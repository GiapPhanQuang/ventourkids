package com.ktbms.iam;

import com.ktbms.iam.config.JwtProperties;
import com.ktbms.iam.domain.entity.Role;
import com.ktbms.iam.domain.entity.User;
import com.ktbms.iam.domain.entity.UserRole;
import com.ktbms.iam.domain.enums.AccountStatus;
import com.ktbms.iam.domain.enums.AuthProvider;
import com.ktbms.iam.security.JwtUtil;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Shared test fixtures for all IAM unit tests.
 * Props Isolation: all test data is synthetic — no real PII (IAM-TDD-001 §4).
 */
@ExtendWith(MockitoExtension.class)
public abstract class BaseIamTestFixture {

    protected static final UUID TEST_USER_ID  =
        UUID.fromString("00000000-0000-4000-8000-000000000001");
    protected static final UUID TEST_ADMIN_ID =
        UUID.fromString("00000000-0000-4000-8000-000000000002");

    protected static final String TEST_EMAIL        = "qa-parent@example.test";
    protected static final String TEST_PHONE        = "+84900000001";
    protected static final String TEST_DISPLAY_NAME = "QA Parent";
    protected static final String TEST_PASSWORD_RAW = "SecureP@ss1";
    protected static final String TEST_PASSWORD_HASH;

    protected static final JwtProperties JWT_PROPS = new JwtProperties(
        "test-jwt-secret-must-be-at-least-256-bits-long-for-hmac-sha256",
        900_000L,
        604_800_000L,
        "test-refresh-token-pepper"
    );

    protected static final JwtUtil JWT_UTIL = new JwtUtil(JWT_PROPS);

    static {
        PasswordEncoder pe = new BCryptPasswordEncoder(4);
        TEST_PASSWORD_HASH = pe.encode(TEST_PASSWORD_RAW);
    }

    protected static Role makeRole(String code) {
        return Role.builder()
            .id(UUID.randomUUID())
            .code(code)
            .name(code)
            .build();
    }

    protected static User makeUser(AccountStatus status) {
        Role role = makeRole("PARENT");
        User user = User.builder()
            .id(TEST_USER_ID)
            .emailHash(com.ktbms.iam.service.AuthService.sha256(
                com.ktbms.iam.service.AuthService.normalizeEmail(TEST_EMAIL)))
            .emailEncrypted(TEST_EMAIL)
            .phoneHash(com.ktbms.iam.service.AuthService.sha256(
                com.ktbms.iam.service.AuthService.normalizePhone(TEST_PHONE)))
            .phoneEncrypted(TEST_PHONE)
            .passwordHash(TEST_PASSWORD_HASH)
            .displayName(TEST_DISPLAY_NAME)
            .status(status)
            .authProvider(AuthProvider.LOCAL)
            .createdAt(Instant.now())
            .updatedAt(Instant.now())
            .roles(new ArrayList<>())
            .sessions(new ArrayList<>())
            .build();

        UserRole ur = UserRole.builder().user(user).role(role).build();
        user.getRoles().add(ur);
        return user;
    }

    protected static User makeAdmin() {
        Role adminRole = makeRole("ADMIN");
        User admin = User.builder()
            .id(TEST_ADMIN_ID)
            .emailHash("admin-hash")
            .displayName("QA Admin")
            .status(AccountStatus.ACTIVE)
            .authProvider(AuthProvider.LOCAL)
            .createdAt(Instant.now())
            .updatedAt(Instant.now())
            .roles(new ArrayList<>())
            .sessions(new ArrayList<>())
            .build();
        admin.getRoles().add(UserRole.builder().user(admin).role(adminRole).build());
        return admin;
    }

    protected List<String> roleCodes(User user) {
        return user.getRoles().stream()
            .map(ur -> ur.getRole().getCode())
            .toList();
    }
}
