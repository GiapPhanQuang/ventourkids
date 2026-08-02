package com.ventourkids.features.identity.repository;

import com.ventourkids.features.identity.entity.School;
import com.ventourkids.features.identity.entity.SchoolStatus;
import com.ventourkids.support.AbstractPostgresIT;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Integration test MẪU — persistence slice chạy trên PostgreSQL thật (Testcontainers)
 * với schema thật từ dump. Mục tiêu: chứng minh khung integration hoạt động
 * (schema nạp được + JPA entity map đúng cột thật + query chạy trên Postgres thật).
 *
 * <p>{@code @DataJpaTest} chỉ nạp tầng JPA (không boot Redis/Kafka/ES/external) và
 * mỗi test chạy trong transaction rollback → dữ liệu sạch giữa các test.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class SchoolRepositoryIT extends AbstractPostgresIT {

    @Autowired
    private SchoolRepository schoolRepository;

    @Test
        // IT-1 — schema nạp được, bảng schools tồn tại & rỗng (không data rác từ dump)
    void schemaLoadedAndSchoolsEmpty() {
        assertEquals(0, schoolRepository.count());
    }

    @Test
        // IT-2 — save → read round-trip trên Postgres thật (JPA map đúng cột + @PrePersist)
    void savesAndReadsBackSchool() {
        School school = new School();
        school.setName("Tiểu học Tích Hợp");
        school.setAddressLine("123 Đường Kiểm Thử");
        school.setPhone("+84900000000");
        // id / createdAt / updatedAt / status do @PrePersist tự set

        School saved = schoolRepository.save(school);
        schoolRepository.flush();

        assertNotNull(saved.getId(), "id sinh bởi @PrePersist");
        Optional<School> found = schoolRepository.findById(saved.getId());
        assertTrue(found.isPresent());
        assertEquals("Tiểu học Tích Hợp", found.get().getName());
        assertEquals(SchoolStatus.PENDING_VERIFICATION, found.get().getStatus());
        assertNotNull(found.get().getCreatedAt());
    }
}
