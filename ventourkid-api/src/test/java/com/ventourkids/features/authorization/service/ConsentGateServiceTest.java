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
    void isAuthorized_delegatesToRepository() {
        UUID planId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        when(authorizationRecordRepository.isAuthorized(planId, studentId, AuthorizationScope.LIVESTREAM_ACCESS))
                .thenReturn(true);

        assertThat(consentGateService.isAuthorized(planId, studentId, AuthorizationScope.LIVESTREAM_ACCESS))
                .isTrue();
    }

    @Test
    void anyAuthorized_returnsFalseWhenEmptyStudents() {
        assertThat(consentGateService.anyAuthorized(
                UUID.randomUUID(), List.of(), AuthorizationScope.MEDIA_VISIBILITY))
                .isFalse();
    }

    @Test
    void anyAuthorized_trueWhenRepositoryFindsRows() {
        UUID planId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        AuthorizationRecord row = new AuthorizationRecord();
        when(authorizationRecordRepository.findAuthorizedStudents(
                planId, List.of(studentId), AuthorizationScope.INDIVIDUAL_TRACKER))
                .thenReturn(List.of(row));

        assertThat(consentGateService.anyAuthorized(
                planId, List.of(studentId), AuthorizationScope.INDIVIDUAL_TRACKER))
                .isTrue();
    }
}
