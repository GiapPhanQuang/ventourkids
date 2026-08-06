package com.ventourkids.features.roster.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Tên hiển thị của học sinh trong roster.
 *
 * <p>Tên thật nằm ở {@code booking_roster_students.full_name_encrypted} (AES-GCM), còn
 * {@code full_name_masked} chỉ là bản che kiểu "P***p". Entity {@code BookingRosterStudent}
 * có {@code @Convert} nên đọc qua JPA là tự giải mã, nhưng nhiều truy vấn dùng JdbcTemplate
 * — đường đó bỏ qua converter và lấy ra đúng chuỗi ciphertext. Helper này để các truy vấn
 * thô giải mã lại cho thống nhất.
 *
 * <p>Thứ tự ưu tiên: tên thật → tên che → "Học sinh {số thứ tự}". Giải mã hỏng (đổi khoá,
 * dữ liệu cũ) thì lùi về tên che chứ không ném lỗi, để một bản ghi lỗi không làm hỏng cả
 * danh sách.
 */
@Component
public class RosterStudentNameResolver {

    private final AesStringConverter converter = new AesStringConverter();
    private final JdbcTemplate jdbcTemplate;

    public RosterStudentNameResolver(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Tên đầy đủ của nhiều học sinh trong MỘT truy vấn — dùng ở tầng đọc, nơi một trang
     * dữ liệu có thể chứa hàng chục khuôn mặt. Tra từng em sẽ thành N+1.
     */
    public Map<UUID, String> resolveByRosterStudentIds(Collection<UUID> rosterStudentIds) {
        if (rosterStudentIds == null || rosterStudentIds.isEmpty()) {
            return Map.of();
        }
        List<UUID> ids = rosterStudentIds.stream()
                .filter(java.util.Objects::nonNull)
                .distinct()
                .toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        String placeholders = ids.stream().map(id -> "?").collect(Collectors.joining(", "));
        Map<UUID, String> names = new LinkedHashMap<>();
        jdbcTemplate.query("""
                SELECT id, full_name_encrypted, full_name_masked, row_number
                FROM booking_roster_students
                WHERE id IN (%s)
                """.formatted(placeholders),
                rs -> {
                    names.put(
                            rs.getObject("id", UUID.class),
                            resolve(
                                    rs.getString("full_name_encrypted"),
                                    rs.getString("full_name_masked"),
                                    (Integer) rs.getObject("row_number")));
                },
                ids.toArray());
        return names;
    }

    public String resolve(String fullNameEncrypted, String fullNameMasked, Integer rowNumber) {
        String decrypted = decryptQuietly(fullNameEncrypted);
        if (StringUtils.hasText(decrypted)) {
            return decrypted.trim();
        }
        if (StringUtils.hasText(fullNameMasked)) {
            return fullNameMasked;
        }
        return rowNumber == null ? null : "Học sinh " + rowNumber;
    }

    private String decryptQuietly(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            return converter.convertToEntityAttribute(value);
        } catch (RuntimeException exception) {
            return null;
        }
    }
}
