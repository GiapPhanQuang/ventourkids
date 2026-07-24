package com.ventourkids.features.identity.repository;

import com.ventourkids.features.identity.entity.School;
import com.ventourkids.features.identity.entity.SchoolStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface SchoolRepository extends JpaRepository<School, UUID>, JpaSpecificationExecutor<School> {
    long countByStatus(SchoolStatus status);

    /** Chống trùng đơn giản khi sale tạo trường managed (ADR-ALT-01) — dedupe key đầy đủ ở Phase 2. */
    java.util.Optional<School> findFirstByNameIgnoreCase(String name);

    // keyword đã là pattern "%...%" viết thường sẵn từ service (KHÔNG CONCAT với bind param trong
    // câu lệnh — cùng lý do tránh lower(bytea) đã gặp ở các repo search khác). unaccent() (V45) để
    // gõ không dấu vẫn tìm ra "Trường ABC".
    @Query(value = "SELECT * FROM schools WHERE unaccent(lower(name)) LIKE unaccent(:keyword) "
            + "ORDER BY name ASC LIMIT 20", nativeQuery = true)
    java.util.List<School> findTop20ByNameUnaccent(@Param("keyword") String keyword);

    // Từ origin/dev — màn quản trị danh sách trường (phân trang).
    Page<School> findByStatus(SchoolStatus status, Pageable pageable);

    Page<School> findByStatusAndNameContainingIgnoreCase(SchoolStatus status, String name, Pageable pageable);
}
