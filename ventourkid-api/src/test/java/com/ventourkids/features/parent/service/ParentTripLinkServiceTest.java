package com.ventourkids.features.parent.service;

import com.ventourkids.features.identity.config.AuthProperties;
import com.ventourkids.features.roster.service.StudentIdentityService;
import com.ventourkids.integration.map4d.Map4dClient;
import com.ventourkids.integration.email.EmailClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentMatchers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.sql.ResultSet;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ParentTripLinkServiceTest {

    @Mock private JdbcTemplate jdbcTemplate;
    @Mock private StringRedisTemplate redisTemplate;
    private final AuthProperties authProperties = new AuthProperties(
            new AuthProperties.Otp(300, 30, 5, 6),
            new AuthProperties.RateLimit(60, 10, 10, 10));
    @Mock private StudentIdentityService studentIdentityService;
    @Mock private EmailClient emailClient;
    @Mock private Map4dClient map4dClient;
    @Mock private TripLinkExpiryPolicy tripLinkExpiryPolicy;

    @InjectMocks private ParentTripLinkService service;

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void listPendingActivitiesBindsTourDatesBeforeParentIdentifiers() throws Exception {
        UUID accountId = UUID.randomUUID();
        UUID profileId = UUID.randomUUID();
        String email = "parent@example.com";
        String emailHash = "email-hash";
        ResultSet resultSet = org.mockito.Mockito.mock(ResultSet.class);
        when(resultSet.getObject("parent_profile_id", UUID.class)).thenReturn(profileId);
        when(resultSet.getString("phone_number")).thenReturn("+84901234567");
        when(resultSet.getString("email")).thenReturn(email);
        when(studentIdentityService.emailLookupHash(email)).thenReturn(emailHash);
        when(jdbcTemplate.queryForObject(
                anyString(), ArgumentMatchers.<RowMapper>any(), eq(accountId)))
                .thenAnswer(invocation -> ((RowMapper) invocation.getArgument(1)).mapRow(resultSet, 0));
        when(jdbcTemplate.query(anyString(), ArgumentMatchers.<RowMapper>any(),
                any(), any(), any(), any())).thenReturn(List.of());

        service.listPendingActivities(accountId);

        java.sql.Date today = java.sql.Date.valueOf(LocalDate.now(TripLinkExpiryPolicy.VIETNAM_ZONE));
        verify(jdbcTemplate).query(
                contains("CASE WHEN b.desired_tour_date"),
                any(RowMapper.class),
                eq(today),
                eq(today),
                eq(profileId),
                eq(emailHash));
    }
}
