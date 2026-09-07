package com.ventourkids.features.authorization.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.authorization.dto.ConsentPackageRequest;
import com.ventourkids.features.authorization.entity.AuthorizationScope;
import com.ventourkids.features.authorization.event.ConsentDeliveryRequestedEvent;
import com.ventourkids.features.authorization.repository.AuthorizationRecordRepository;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executor;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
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
    @Mock private AuthorizationRecordRepository authorizationRecordRepository;
    @Mock private OperationPlan plan;
    @Mock private BookingRosterStudent student;

    @Test
    void createAndDispatchRejectsLegacyStudentBeforeLinksOrEvent() {
        UUID planId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        when(planRepository.findById(planId)).thenReturn(Optional.of(plan));
        when(plan.getRosterLockedAt()).thenReturn(Instant.now());
        when(plan.getPlannedDate()).thenReturn(LocalDate.now().plusDays(2));
        when(consentDeadlinePolicy.resolveReminderSchedule(null, null)).thenReturn(List.of());
        when(student.getId()).thenReturn(studentId);
        when(student.getParentEmail()).thenReturn(null);
        when(studentRepository.findByOperationPlan_IdAndRosterStatus(planId, RosterStatus.ACTIVE))
                .thenReturn(List.of(student));

        List<Runnable> queued = new ArrayList<>();
        ParentConsentInvitationService service = service(queued::add);
        ConsentPackageRequest request = new ConsentPackageRequest(
                "v1", "Consent", "Notice", Instant.now().plusSeconds(3600),
                Map.of(AuthorizationScope.FACE_ATTENDANCE.name(), "Face"), null, null,
                Set.of(studentId), null);

        assertThatThrownBy(() -> service.createAndDispatch(planId, request))
                .isInstanceOf(AppException.class)
                .satisfies(error -> assertThat(((AppException) error).getCode())
                        .isEqualTo("CONSENT_PARENT_EMAIL_REQUIRED"));
        assertThat(queued).isEmpty();
        verifyNoInteractions(consentRepository, eventPublisher);
        verify(planRepository, never()).save(plan);
    }

    @Test
    void createAndDispatchQueuesStudentWorkAfterHttpReturns() throws Exception {
        UUID planId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        when(planRepository.findById(planId)).thenReturn(Optional.of(plan));
        when(plan.getRosterLockedAt()).thenReturn(Instant.now());
        when(plan.getPlannedDate()).thenReturn(LocalDate.now().plusDays(2));
        when(consentDeadlinePolicy.resolveReminderSchedule(null, null)).thenReturn(List.of());
        when(student.getId()).thenReturn(studentId);
        when(student.getSchoolId()).thenReturn(UUID.randomUUID());
        when(student.getFullName()).thenReturn("Nguyễn An");
        when(student.getParentEmail()).thenReturn("parent@example.com");
        when(student.getParentPhone()).thenReturn("0900000000");
        when(studentRepository.findByOperationPlan_IdAndRosterStatus(planId, RosterStatus.ACTIVE))
                .thenReturn(List.of(student));
        when(consentConfigurationService.publicBaseUrl()).thenReturn("https://app.test");
        when(consentRepository.findTourName(planId)).thenReturn("Tour Đà Lạt");
        when(consentRepository.findActiveLink(planId, studentId)).thenReturn(List.of());
        when(objectMapper.writeValueAsString(any())).thenReturn("{}");

        List<Runnable> queued = new ArrayList<>();
        ParentConsentInvitationService service = service(queued::add);
        ConsentPackageRequest request = new ConsentPackageRequest(
                "v1", "Consent", "Notice", Instant.now().plusSeconds(3600),
                Map.of(AuthorizationScope.FACE_ATTENDANCE.name(), "Face"), null, null,
                Set.of(studentId), null);

        Map<String, Object> result = service.createAndDispatch(planId, request);

        assertThat(result.get("status")).isEqualTo("STARTED");
        assertThat(result.get("queued")).isEqualTo(1);
        assertThat(queued).hasSize(1);
        verify(planRepository).save(plan);
        verify(consentRepository, never()).insertTripLink(any(), any(), any(), any(), any());
        verifyNoInteractions(eventPublisher);

        queued.get(0).run();

        verify(consentRepository).insertTripLink(any(), any(), any(), any(), any());
        verify(eventPublisher).publishEvent(any(ConsentDeliveryRequestedEvent.class));
    }

    private ParentConsentInvitationService service(Executor executor) {
        return new ParentConsentInvitationService(
                planRepository, studentRepository, authorizationService, consentRepository, objectMapper, redis,
                null, emailClient, eventPublisher, consentConfigurationService,
                consentDeadlinePolicy, consentGateService, authorizationRecordRepository,
                executor, new ImmediateTransactionManager());
    }

    private static final class ImmediateTransactionManager implements PlatformTransactionManager {
        @Override
        public TransactionStatus getTransaction(TransactionDefinition definition) {
            return new SimpleTransactionStatus();
        }

        @Override
        public void commit(TransactionStatus status) {
        }

        @Override
        public void rollback(TransactionStatus status) {
        }
    }
}
