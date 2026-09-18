package com.ventourkids.features.authorization.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.authorization.entity.AuthorizationRecord;
import com.ventourkids.features.authorization.entity.AuthorizationScope;
import com.ventourkids.features.authorization.repository.AuthorizationRecordRepository;
import com.ventourkids.features.authorization.repository.ConsentJdbcRepository;
import com.ventourkids.features.authorization.repository.ConsentJdbcRepository.OverdueStudentRow;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FaceConsentDeadlineServiceTest {

    private static final UUID PLAN_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID STUDENT_ID = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");

    @Mock
    private ConsentJdbcRepository consentJdbcRepository;
    @Mock
    private AuthorizationRecordRepository authorizationRecordRepository;

    private FaceConsentDeadlineService service;

    @BeforeEach
    void setUp() {
        service = new FaceConsentDeadlineService(
                consentJdbcRepository, authorizationRecordRepository, new ObjectMapper());
    }

    @Test
    void autoDecline_whenNoneOverdue_returnsZero() {
        when(consentJdbcRepository.findOverduePendingFaceConsentStudents()).thenReturn(List.of());

        assertThat(service.autoDeclineOverdueFaceConsents()).isZero();
    }

    @Test
    void autoDecline_savesDeadlineTimeoutRecord() {
        OverdueStudentRow row = new OverdueStudentRow(PLAN_ID, STUDENT_ID, Instant.parse("2026-08-01T00:00:00Z"));

        when(consentJdbcRepository.findOverduePendingFaceConsentStudents()).thenReturn(List.of(row));
        when(authorizationRecordRepository.isAuthorized(
                PLAN_ID, STUDENT_ID, AuthorizationScope.FACE_ATTENDANCE))
                .thenReturn(false);
        when(authorizationRecordRepository.supersedeActive(
                eq(PLAN_ID), eq(STUDENT_ID), eq(AuthorizationScope.FACE_ATTENDANCE), any(Instant.class)))
                .thenReturn(0);
        when(authorizationRecordRepository.save(any(AuthorizationRecord.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        int inserted = service.autoDeclineOverdueFaceConsents();

        assertThat(inserted).isEqualTo(1);
        ArgumentCaptor<AuthorizationRecord> captor = ArgumentCaptor.forClass(AuthorizationRecord.class);
        verify(authorizationRecordRepository).save(captor.capture());
        AuthorizationRecord saved = captor.getValue();
        assertThat(saved.getScope()).isEqualTo(AuthorizationScope.FACE_ATTENDANCE);
        assertThat(saved.isAuthorized()).isFalse();
        assertThat(saved.getConfirmationChannel()).isEqualTo(AuthorizationRecord.CHANNEL_DEADLINE_TIMEOUT);
        assertThat(saved.getRosterStudentId()).isEqualTo(STUDENT_ID);
        verify(consentJdbcRepository).patchPendingTripLinkAttrs(eq(PLAN_ID), eq(STUDENT_ID), any());
        verify(authorizationRecordRepository).supersedeActive(
                eq(PLAN_ID), eq(STUDENT_ID), eq(AuthorizationScope.FACE_ATTENDANCE), any(Instant.class));
    }

    @Test
    void autoDecline_skipsWhenAlreadyAuthorized() {
        OverdueStudentRow row = new OverdueStudentRow(PLAN_ID, STUDENT_ID, Instant.parse("2026-08-01T00:00:00Z"));

        when(consentJdbcRepository.findOverduePendingFaceConsentStudents()).thenReturn(List.of(row));
        when(authorizationRecordRepository.isAuthorized(
                PLAN_ID, STUDENT_ID, AuthorizationScope.FACE_ATTENDANCE))
                .thenReturn(true);

        assertThat(service.autoDeclineOverdueFaceConsents()).isZero();
        verify(authorizationRecordRepository, never()).save(any());
    }
}
