package com.ventourkids.features.authorization.service;

import com.ventourkids.features.authorization.entity.AuthorizationRecord;
import com.ventourkids.features.authorization.entity.AuthorizationScope;
import com.ventourkids.features.authorization.repository.AuthorizationRecordRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ConsentGateServiceTest {

    @Mock
    private AuthorizationRecordRepository authorizationRecordRepository;

    private ConsentGateService consentGateService;

    @BeforeEach
    void setUp() {
        consentGateService = new ConsentGateService(authorizationRecordRepository);
    }

    @Test
    void isAuthorized_returnsFalseWhenArgsMissing() {
        assertThat(consentGateService.isAuthorized(null, UUID.randomUUID(), AuthorizationScope.FACE_ATTENDANCE))
                .isFalse();
        assertThat(consentGateService.isAuthorized(UUID.randomUUID(), null, AuthorizationScope.FACE_ATTENDANCE))
                .isFalse();
        assertThat(consentGateService.isAuthorized(UUID.randomUUID(), UUID.randomUUID(), null))
                .isFalse();
    }

    @Test
    void isAuthorized_faceDelegatesToRepository() {
        UUID planId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        when(authorizationRecordRepository.isAuthorized(planId, studentId, AuthorizationScope.FACE_ATTENDANCE))
                .thenReturn(true);

        assertThat(consentGateService.isAuthorized(planId, studentId, AuthorizationScope.FACE_ATTENDANCE))
                .isTrue();
    }

    @Test
    void isAuthorized_mandatoryTourTermsAlwaysAllowed() {
        UUID planId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();

        assertThat(consentGateService.isAuthorized(planId, studentId, AuthorizationScope.LIVESTREAM_ACCESS))
                .isTrue();
        assertThat(consentGateService.isAuthorized(planId, studentId, AuthorizationScope.MEDIA_VISIBILITY))
                .isTrue();
        assertThat(consentGateService.isAuthorized(planId, studentId, AuthorizationScope.GPS_TRACKING))
                .isTrue();
        verify(authorizationRecordRepository, never()).isAuthorized(planId, studentId, AuthorizationScope.LIVESTREAM_ACCESS);
    }

    @Test
    void anyAuthorized_returnsFalseWhenEmptyStudents() {
        assertThat(consentGateService.anyAuthorized(
                UUID.randomUUID(), List.of(), AuthorizationScope.FACE_ATTENDANCE))
                .isFalse();
    }

    @Test
    void anyAuthorized_mandatoryTourTermsAlwaysAllowed() {
        UUID planId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();

        assertThat(consentGateService.anyAuthorized(
                planId, List.of(studentId), AuthorizationScope.GPS_TRACKING))
                .isTrue();
    }

    @Test
    void anyAuthorized_faceDelegatesToRepository() {
        UUID planId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        AuthorizationRecord row = new AuthorizationRecord();
        when(authorizationRecordRepository.findAuthorizedStudents(
                planId, List.of(studentId), AuthorizationScope.FACE_ATTENDANCE))
                .thenReturn(List.of(row));

        assertThat(consentGateService.anyAuthorized(
                planId, List.of(studentId), AuthorizationScope.FACE_ATTENDANCE))
                .isTrue();
    }

    @Test
    void isFaceAttendanceDeclined_trueWhenActiveUnauthorizedRecord() {
        UUID planId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        AuthorizationRecord declined = new AuthorizationRecord();
        declined.setAuthorized(false);
        when(authorizationRecordRepository.findActive(
                planId, studentId, AuthorizationScope.FACE_ATTENDANCE))
                .thenReturn(java.util.Optional.of(declined));

        assertThat(consentGateService.isFaceAttendanceDeclined(planId, studentId)).isTrue();
    }

    @Test
    void isFaceAttendanceDeclined_falseWhenAuthorizedOrMissing() {
        UUID planId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        AuthorizationRecord granted = new AuthorizationRecord();
        granted.setAuthorized(true);
        when(authorizationRecordRepository.findActive(
                planId, studentId, AuthorizationScope.FACE_ATTENDANCE))
                .thenReturn(java.util.Optional.of(granted));

        assertThat(consentGateService.isFaceAttendanceDeclined(planId, studentId)).isFalse();

        when(authorizationRecordRepository.findActive(
                planId, studentId, AuthorizationScope.FACE_ATTENDANCE))
                .thenReturn(java.util.Optional.empty());
        assertThat(consentGateService.isFaceAttendanceDeclined(planId, studentId)).isFalse();
    }
}
