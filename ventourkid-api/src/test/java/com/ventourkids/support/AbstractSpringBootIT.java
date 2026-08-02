package com.ventourkids.support;

import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.entity.AccountStatus;
import com.ventourkids.features.identity.repository.AccountRepository;
import com.ventourkids.security.jwt.JwtTokenProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import java.util.List;
import java.util.UUID;

/**
 * Base cho integration test FULL-CONTEXT (@SpringBootTest): boot toàn bộ Spring app
 * trên PostgreSQL (pgvector) + Redis thật do Testcontainers dựng; external tắt qua profile "test";
 * scheduling tắt (SchedulingConfig @Profile("!test")).
 *
 * <p>Cấu hình "chuẩn": {@code @ServiceConnection} (tự wire datasource/redis), {@code @Transactional}
 * (rollback mỗi test), schema thật từ {@code schema/schema_only.sql} + {@code ddl-auto: none}.
 * Container static + cấu hình đồng nhất → Spring cache context, boot 1 lần cho nhiều IT.
 *
 * <p>Cung cấp sẵn cho subclass: {@link #mockMvc}, và helper giả lập role
 * {@link #tokenWithPermissions(String...)} — phát JWT thật mang claim {@code permissions}
 * (cách duy nhất chuẩn cho app này, vì JwtAuthenticationFilter nạp quyền từ DB rồi fallback claim;
 * {@code user()}/{@code @WithMockUser} KHÔNG có tác dụng ở full-context).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
public abstract class AbstractSpringBootIT {

    // Singleton container pattern: start MỘT LẦN, KHÔNG dừng giữa các class (không dùng @Container/
    // @Testcontainers — vốn dừng container sau mỗi class → class sau mất kết nối 08001). Ryuk dọn khi JVM thoát.
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>(
            DockerImageName.parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres"))
            .withInitScript("schema/schema_only.sql");

    @ServiceConnection(name = "redis")
    static final GenericContainer<?> REDIS = new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
            .withExposedPorts(6379);

    static {
        POSTGRES.start();
        REDIS.start();
    }

    @Autowired
    protected MockMvc mockMvc;
    @Autowired
    protected AccountRepository accountRepository;
    @Autowired
    protected JwtTokenProvider jwtTokenProvider;

    /**
     * Phát access token thật cho một actor account (không gán role trong DB) với đúng bộ
     * permission cần kiểm. Filter tra DB rỗng → fallback claim {@code permissions} của token.
     */
    protected String tokenWithPermissions(String... permissions) {
        Account actor = new Account();
        actor.setEmail("it-actor-" + UUID.randomUUID() + "@example.test");
        actor.setStatus(AccountStatus.ACTIVE);
        actor = accountRepository.saveAndFlush(actor);
        return jwtTokenProvider.generateAccessToken(actor, List.of(), List.of(permissions));
    }

    /** Header Authorization value cho token. */
    protected static String bearer(String token) {
        return "Bearer " + token;
    }
}
