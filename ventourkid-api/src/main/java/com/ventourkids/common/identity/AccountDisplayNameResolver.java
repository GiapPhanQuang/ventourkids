package com.ventourkids.common.identity;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/**
 * Tên hiển thị của một tài khoản, dùng khi ghi bình luận.
 * Tên được lưu kèm (denormalize) vào bản ghi bình luận thay vì tra lại lúc đọc: bình luận là
 * ảnh chụp tại thời điểm viết, và người xem khác không nhất thiết được phép đọc hồ sơ người viết.
 */
@Component
public class AccountDisplayNameResolver {
    private final JdbcTemplate jdbcTemplate;

    public AccountDisplayNameResolver(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public String resolve(UUID accountId) {
        if (accountId == null) {
            return null;
        }
        List<String> names = jdbcTemplate.queryForList("""
                SELECT COALESCE(NULLIF(up.full_name, ''), a.email)
                FROM accounts a
                LEFT JOIN user_profiles up ON up.account_id = a.id
                WHERE a.id = ?
                LIMIT 1
                """,
                String.class,
                accountId);
        return names.isEmpty() ? null : names.get(0);
    }
}
