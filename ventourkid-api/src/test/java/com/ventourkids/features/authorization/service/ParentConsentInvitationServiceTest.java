package com.ventourkids.features.authorization.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.authorization.dto.ConsentPackageRequest;
import com.ventourkids.features.authorization.entity.AuthorizationScope;
import com.ventourkids.features.authorization.repository.ConsentJdbcRepository;
import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.entity.RosterStatus;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.integration.email.EmailClient;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ParentConsentInvitationServiceTest {
    @Mock private OperationPlanRepository planRepository;
    @Mock private BookingRosterStudentRepository studentRepository;
    @Mock private AuthorizationRecordService authorizationService;
    @Mock private ConsentJdbcRepository consentRepository;
    @Mock private ObjectMapper objectMapper;
    @Mock private StringRedisTemplate redis;
    @Mock private EmailClient emailClient;
    @Mock private ApplicationEventPublisher eventPublisher;
    @Mock private ConsentConfigurationService consentConfigurationService;
    @Mock private FaceConsentDeadlinePolicy consentDeadlinePolicy;
    @Mock private ConsentGateService consentGateService;
    @Mock private OperationPlan plan;
    @Mock private BookingRosterStudent student;

    @Test
    void createAndDispatchRejectsLegacyStudentBeforeLinksOrEvent() {
        UUID planId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        when(planRepository.findById(planId)).thenReturn(Optional.of(plan));
        when(plan.getRosterLockedAt()).thenReturn(Instant.now());
        when(plan.getPlannedDate()).thenReturn(LocalDate.now().plusDays(2));
        when(consentDeadlinePolicy.resolveReminderSchedule(null, null)).thenReturn(java.util.List.of());
        when(student.getId()).thenReturn(studentId);
        when(student.getParentEmail()).thenReturn(null);
        when(studentRepository.findByOperationPlan_IdAndRosterStatus(planId, RosterStatus.ACTIVE))
                .thenReturn(java.util.List.of(student));

        ParentConsentInvitationService service = new ParentConsentInvitationService(
                planRepository, studentRepository, authorizationService, consentRepository, objectMapper, redis,
                null, emailClient, eventPublisher, consentConfigurationService,
                consentDeadlinePolicy, consentGateService, null);
        ConsentPackageRequest request = new ConsentPackageRequest(
                "v1", "Consent", "Notice", Instant.now().plusSeconds(3600),
                Map.of(AuthorizationScope.FACE_ATTENDANCE.name(), "Face"), null, null,
                Set.of(studentId), null);

        assertThatThrownBy(() -> service.createAndDispatch(planId, request))
                .isInstanceOf(AppException.class)
                .satisfies(error -> assertThat(((AppException) error).getCode())
                        .isEqualTo("CONSENT_PARENT_EMAIL_REQUIRED"));
        verifyNoInteractions(consentRepository, eventPublisher);
        verify(planRepository, never()).save(plan);
    }
}
