package com.ventourkids.features.parent.service;

import com.ventourkids.features.parent.repository.ParentInvitationRepository;
import com.ventourkids.features.parent.repository.TripFieldGrantRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;

@ExtendWith(MockitoExtension.class)
class InvitationExpiryJobTest {

    @Mock
    private ParentInvitationRepository invitationRepository;
    @Mock
    private TripFieldGrantRepository grantRepository;
    @Mock
    private JdbcTemplate jdbcTemplate;

    @Test
    void normalizesInvalidActiveLinksBeforeExpiringOverdueLinks() {
        when(invitationRepository.expireAllPendingPastDue(any(Instant.class))).thenReturn(0);
        when(grantRepository.expireAllPastDue(any(Instant.class))).thenReturn(0);
        when(jdbcTemplate.update(anyString())).thenReturn(1);
        when(jdbcTemplate.update(anyString(), any(Timestamp.class))).thenReturn(0);

        InvitationExpiryJob job = new InvitationExpiryJob(invitationRepository, grantRepository, jdbcTemplate);

        assertThat(job.expireOverdueWithStats().tripLinks()).isZero();

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).update(sql.capture());
        List<String> statements = sql.getAllValues();
        assertThat(statements).anyMatch(value -> value.contains("GREATEST")
                && value.contains("created_at + INTERVAL '7 days'")
                && value.contains("Asia/Ho_Chi_Minh"));
        verify(jdbcTemplate, times(1)).update(anyString(), any(Timestamp.class));
    }
}
