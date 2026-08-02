package com.ventourkids.features.notification.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
public class NotificationRecipientResolver {

    private final JdbcTemplate jdbcTemplate;

    public NotificationRecipientResolver(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Set<UUID> findActiveAccountIdsByRoleTypes(Collection<String> roleTypes) {
        if (roleTypes == null || roleTypes.isEmpty()) {
            return Set.of();
        }
        List<String> roles = roleTypes.stream()
                .filter(role -> role != null && !role.isBlank())
                .distinct()
                .toList();
        if (roles.isEmpty()) {
            return Set.of();
        }
        String placeholders = roles.stream().map(role -> "?").collect(Collectors.joining(", "));
        return jdbcTemplate.query("""
                SELECT DISTINCT up.account_id
                FROM user_profiles up
                JOIN accounts a ON a.id = up.account_id
                WHERE up.role_type IN (%s)
                  AND COALESCE(up.status, 'ACTIVE') = 'ACTIVE'
                  AND COALESCE(a.status, 'ACTIVE') = 'ACTIVE'
                  AND up.account_id IS NOT NULL
                """.formatted(placeholders),
                (rs, rowNum) -> rs.getObject("account_id", UUID.class),
                roles.toArray()).stream().collect(Collectors.toCollection(LinkedHashSet::new));
    }

    public Set<UUID> findAccountIdsByProfileIds(Collection<UUID> profileIds) {
        if (profileIds == null || profileIds.isEmpty()) {
            return Set.of();
        }
        List<UUID> ids = profileIds.stream().filter(id -> id != null).distinct().toList();
        if (ids.isEmpty()) {
            return Set.of();
        }
        String placeholders = ids.stream().map(id -> "?").collect(Collectors.joining(", "));
        return jdbcTemplate.query("""
                SELECT DISTINCT up.account_id
                FROM user_profiles up
                JOIN accounts a ON a.id = up.account_id
                WHERE up.id IN (%s)
                  AND COALESCE(up.status, 'ACTIVE') = 'ACTIVE'
                  AND COALESCE(a.status, 'ACTIVE') = 'ACTIVE'
                  AND up.account_id IS NOT NULL
                """.formatted(placeholders),
                (rs, rowNum) -> rs.getObject("account_id", UUID.class),
                ids.toArray()).stream().collect(Collectors.toCollection(LinkedHashSet::new));
    }

    public Set<UUID> findBookingStakeholderAccountIds(UUID bookingId, boolean includeSchoolRep, boolean includeSales) {
        if (bookingId == null) {
            return Set.of();
        }
        String schoolRepSelect = includeSchoolRep ? "school_rep.account_id" : "NULL::uuid";
        String salesSelect = includeSales ? "sales.account_id" : "NULL::uuid";
        return jdbcTemplate.query("""
                SELECT DISTINCT account_id
                FROM (
                    SELECT %s AS account_id
                    FROM bookings b
                    LEFT JOIN user_profiles school_rep ON school_rep.id = b.school_representative_profile_id
                    LEFT JOIN accounts school_rep_account ON school_rep_account.id = school_rep.account_id
                    WHERE b.id = ?
                      AND COALESCE(school_rep.status, 'ACTIVE') = 'ACTIVE'
                      AND COALESCE(school_rep_account.status, 'ACTIVE') = 'ACTIVE'
                    UNION ALL
                    SELECT %s AS account_id
                    FROM bookings b
                    LEFT JOIN user_profiles sales ON sales.id = b.sales_staff_profile_id
                    LEFT JOIN accounts sales_account ON sales_account.id = sales.account_id
                    WHERE b.id = ?
                      AND COALESCE(sales.status, 'ACTIVE') = 'ACTIVE'
                      AND COALESCE(sales_account.status, 'ACTIVE') = 'ACTIVE'
                ) x
                WHERE account_id IS NOT NULL
                """.formatted(schoolRepSelect, salesSelect),
                (rs, rowNum) -> rs.getObject("account_id", UUID.class),
                bookingId,
                bookingId).stream().collect(Collectors.toCollection(LinkedHashSet::new));
    }
}
