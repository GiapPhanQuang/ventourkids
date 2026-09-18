package com.ventourkids.features.parent.service;

import com.ventourkids.features.identity.config.AuthProperties;
import com.ventourkids.features.parent.repository.ParentTripLinkJdbcRepository;
import com.ventourkids.features.parent.repository.ParentTripLinkJdbcRepository.ParentContextRow;
import com.ventourkids.features.roster.service.StudentIdentityService;
import com.ventourkids.integration.email.EmailClient;
import com.ventourkids.integration.map4d.Map4dClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ParentTripLinkServiceTest {

    @Mock private ParentTripLinkJdbcRepository parentTripLinkJdbcRepository;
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
    void listPendingActivitiesBindsTourDatesBeforeParentIdentifiers() {
        UUID accountId = UUID.randomUUID();
        UUID profileId = UUID.randomUUID();
        String email = "parent@example.com";
        String emailHash = "email-hash";
        when(parentTripLinkJdbcRepository.findParentContextRow(accountId))
                .thenReturn(Optional.of(new ParentContextRow(profileId, "+84901234567", email)));
        when(studentIdentityService.emailLookupHash(email)).thenReturn(emailHash);
        when(parentTripLinkJdbcRepository.findPendingActivities(
                eq(profileId), eq(emailHash), eq(Date.valueOf(LocalDate.now(TripLinkExpiryPolicy.VIETNAM_ZONE)))))
                .thenReturn(List.of());

        service.listPendingActivities(accountId);

        Date today = Date.valueOf(LocalDate.now(TripLinkExpiryPolicy.VIETNAM_ZONE));
        verify(parentTripLinkJdbcRepository).findPendingActivities(profileId, emailHash, today);
    }
}
