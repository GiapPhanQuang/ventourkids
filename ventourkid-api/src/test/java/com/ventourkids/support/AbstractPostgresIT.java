package com.ventourkids.support;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/**
 * Base cho integration test dùng Testcontainers.
 *
 * <p>Bật một container PostgreSQL tạm (image có pgvector — schema dump phụ thuộc
 * {@code extensions.vector}), nạp schema thật từ {@code src/test/resources/schema/schema_only.sql},
 * rồi wire datasource của Spring vào container qua {@link DynamicPropertySource}.
 * Container tự tắt/xoá sau khi test xong — KHÔNG đụng DB local/Supabase.
 *
 * <p>Điều kiện: Docker đang chạy trên máy/CI.
 */
@Testcontainers
public abstract class AbstractPostgresIT {

    @Container
    protected static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>(
            DockerImageName.parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres"))
            .withInitScript("schema/schema_only.sql");

    @DynamicPropertySource
    static void datasourceProps(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        // Schema đã nạp từ init script → Hibernate KHÔNG tự tạo/validate.
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "none");
        registry.add("spring.sql.init.mode", () -> "never");
    }
}
