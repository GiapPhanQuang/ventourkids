package com.ventourkids.features.authorization.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.authorization.entity.AuthorizationRecord;
import com.ventourkids.features.authorization.entity.AuthorizationScope;
import com.ventourkids.features.authorization.repository.AuthorizationRecordRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FaceConsentDeadlineServiceTest {

    private static final UUID PLAN_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID STUDENT_ID = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");

    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private AuthorizationRecordRepository authorizationRecordRepository;

    private FaceConsentDeadlineService service;

    @BeforeEach
    void setUp() {
        service = new FaceConsentDeadlineService(jdbcTemplate, authorizationRecordRepository, new ObjectMapper());
    }

    @Test
    @SuppressWarnings("unchecked")
    void autoDecline_whenNoneOverdue_returnsZero() {
        when(jdbcTemplate.query(anyString(), any(RowMapper.class))).thenReturn(List.of());

        assertThat(service.autoDeclineOverdueFaceConsents()).isZero();
    }

    @Test
    @SuppressWarnings("unchecked")
    void autoDecline_savesDeadlineTimeoutRecord() throws Exception {
        Class<?> overdueClass = Class.forName(
                "com.ventourkids.features.authorization.service.FaceConsentDeadlineService$OverdueStudent");
        var ctor = overdueClass.getDeclaredConstructor(UUID.class, UUID.class, Instant.class);
        ctor.setAccessible(true);
        Object row = ctor.newInstance(PLAN_ID, STUDENT_ID, Instant.parse("2026-08-01T00:00:00Z"));

        when(jdbcTemplate.query(anyString(), any(RowMapper.class))).thenReturn(List.of(row));
        when(authorizationRecordRepository.isAuthorized(
                PLAN_ID, STUDENT_ID, AuthorizationScope.FACE_ATTENDANCE))
                .thenReturn(false);
        when(authorizationRecordRepository.supersedeActive(
                eq(PLAN_ID), eq(STUDENT_ID), eq(AuthorizationScope.FACE_ATTENDANCE), any(Instant.class)))
                .thenReturn(0);
        when(authorizationRecordRepository.save(any(AuthorizationRecord.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(jdbcTemplate.update(anyString(), any(), eq(PLAN_ID), eq(STUDENT_ID))).thenReturn(1);

        int inserted = service.autoDeclineOverdueFaceConsents();

        assertThat(inserted).isEqualTo(1);
        ArgumentCaptor<AuthorizationRecord> captor = ArgumentCaptor.forClass(AuthorizationRecord.class);
        verify(authorizationRecordRepository).save(captor.capture());
        AuthorizationRecord saved = captor.getValue();
        assertThat(saved.getScope()).isEqualTo(AuthorizationScope.FACE_ATTENDANCE);
        assertThat(saved.isAuthorized()).isFalse();
        assertThat(saved.getConfirmationChannel()).isEqualTo(AuthorizationRecord.CHANNEL_DEADLINE_TIMEOUT);
        assertThat(saved.getRosterStudentId()).isEqualTo(STUDENT_ID);
        verify(jdbcTemplate).update(anyString(), any(), eq(PLAN_ID), eq(STUDENT_ID));
        verify(authorizationRecordRepository).supersedeActive(
                eq(PLAN_ID), eq(STUDENT_ID), eq(AuthorizationScope.FACE_ATTENDANCE), any(Instant.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void autoDecline_skipsWhenAlreadyAuthorized() throws Exception {
        Class<?> overdueClass = Class.forName(
                "com.ventourkids.features.authorization.service.FaceConsentDeadlineService$OverdueStudent");
        var ctor = overdueClass.getDeclaredConstructor(UUID.class, UUID.class, Instant.class);
        ctor.setAccessible(true);
        Object row = ctor.newInstance(PLAN_ID, STUDENT_ID, Instant.parse("2026-08-01T00:00:00Z"));

        when(jdbcTemplate.query(anyString(), any(RowMapper.class))).thenReturn(List.of(row));
        when(authorizationRecordRepository.isAuthorized(
                PLAN_ID, STUDENT_ID, AuthorizationScope.FACE_ATTENDANCE))
                .thenReturn(true);

        assertThat(service.autoDeclineOverdueFaceConsents()).isZero();
        verify(authorizationRecordRepository, org.mockito.Mockito.never()).save(any());
    }
}
