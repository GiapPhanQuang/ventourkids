package com.ventourkids.features.parent.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.roster.service.StudentIdentityService;
import com.ventourkids.integration.map4d.Map4dClient;
import com.ventourkids.integration.sms.SmsClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * Unit test cho {@link ParentTripLinkService} — mọi thao tác liên kết chuyến đi đều phải giải được
 * profile PARENT của tài khoản trước; không có thì chặn với PAR-014 (không rò rỉ dữ liệu chuyến).
 */
@ExtendWith(MockitoExtension.class)
class ParentTripLinkServiceTest {

    @Mock private JdbcTemplate jdbcTemplate;
    @Mock private StringRedisTemplate redisTemplate;
    @Mock private StudentIdentityService studentIdentityService;
    @Mock private SmsClient smsClient;
    @Mock private Map4dClient map4dClient;

    private ParentTripLinkService service;

    private final UUID parentAccountId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        // AuthProperties is a record (not mockable) and unused on the guarded read paths under test.
        service = new ParentTripLinkService(
                jdbcTemplate, redisTemplate, null, studentIdentityService, smsClient, map4dClient);
    }

    @Test
    void listPendingActivitiesRejectsAccountWithoutParentProfile() {
        when(jdbcTemplate.queryForObject(anyString(), any(RowMapper.class), any()))
                .thenThrow(new EmptyResultDataAccessException(1));

        assertThatThrownBy(() -> service.listPendingActivities(parentAccountId))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Parent profile not found for account");
    }

    @Test
    void getPendingTourPackageRejectsAccountWithoutParentProfile() {
        when(jdbcTemplate.queryForObject(anyString(), any(RowMapper.class), any()))
                .thenThrow(new EmptyResultDataAccessException(1));

        assertThatThrownBy(() -> service.getPendingTourPackage(parentAccountId, UUID.randomUUID()))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Parent profile not found for account");
    }
}
