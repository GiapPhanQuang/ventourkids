package com.ventourkids.features.retention.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.retention.entity.RetentionCategory;
import com.ventourkids.management.admin.repository.SystemPolicyRepository;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MediaRetentionStatusServiceTest {

    @Test
    void describe_marksBannerWithinSevenDays() {
        SystemPolicyRepository systemPolicyRepository = mock(SystemPolicyRepository.class);
        when(systemPolicyRepository.findByCode(any())).thenReturn(Optional.empty());
        MediaRetentionStatusService service = new MediaRetentionStatusService(
                new RetentionPolicyResolver(systemPolicyRepository, new ObjectMapper()));

        Instant completedAt = LocalDate.now(ZoneOffset.UTC).minusDays(25).atStartOfDay().toInstant(ZoneOffset.UTC);
        Map<String, Object> status = service.describe(completedAt, ZoneOffset.UTC);

        assertThat((Long) status.get("media_retention_days_remaining")).isEqualTo(5L);
        assertThat(status.get("show_media_retention_banner")).isEqualTo(true);
        assertThat(service.mediaRetentionDays()).isEqualTo(30);
    }
}
