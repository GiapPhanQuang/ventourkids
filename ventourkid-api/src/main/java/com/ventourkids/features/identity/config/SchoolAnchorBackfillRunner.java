package com.ventourkids.features.identity.config;

import com.ventourkids.features.identity.entity.School;
import com.ventourkids.features.identity.repository.SchoolRepository;
import com.ventourkids.management.schoolanchor.SchoolAnchorService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Đảm bảo MỌI trường hiện có đều có điểm-neo đón/trả (ADR-BOOKING-student-pickup-dropoff-and-school-anchor).
 * Trường mới đã được {@code ManagedSchoolService}/Booking tạo neo khi cần; runner này backfill dữ liệu
 * cũ + các đường tạo trường khác (đăng ký). Idempotent — chỉ tạo phần còn thiếu.
 */
@Component
@Order(100)
public class SchoolAnchorBackfillRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SchoolAnchorBackfillRunner.class);

    private final SchoolRepository schoolRepository;
    private final SchoolAnchorService schoolAnchorService;

    public SchoolAnchorBackfillRunner(SchoolRepository schoolRepository, SchoolAnchorService schoolAnchorService) {
        this.schoolRepository = schoolRepository;
        this.schoolAnchorService = schoolAnchorService;
    }

    @Override
    public void run(ApplicationArguments args) {
        int count = 0;
        for (School school : schoolRepository.findAll()) {
            try {
                schoolAnchorService.ensureAnchor(school.getId(), school.getName(), school.getAddressLine());
                count++;
            } catch (RuntimeException ex) {
                log.warn("Không tạo được điểm-neo cho trường {} ({}): {}", school.getId(), school.getName(),
                        ex.getMessage());
            }
        }
        log.info("Đã đảm bảo điểm-neo đón/trả cho {} trường", count);
    }
}
