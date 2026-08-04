package com.ventourkids.features.authorization.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.authorization.dto.AuthorizationRecordResponse;
import com.ventourkids.features.authorization.dto.RecordAuthorizationsRequest;
import com.ventourkids.features.authorization.entity.AuthorizationRecord;
import com.ventourkids.features.authorization.entity.AuthorizationScope;
import com.ventourkids.features.authorization.repository.AuthorizationRecordRepository;
import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.entity.BookingChannel;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.identity.repository.SchoolRepresentativeProfileRepository;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthorizationRecordServiceTest {

    @Mock AuthorizationRecordRepository authorizationRecordRepository;
    @Mock OperationPlanRepository operationPlanRepository;
    @Mock BookingRepository bookingRepository;
    @Mock BookingRosterStudentRepository bookingRosterStudentRepository;
    @Mock SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository;
    @Mock JdbcTemplate jdbcTemplate;

    private AuthorizationRecordService service;
    private UUID planId;
    private UUID bookingId;
    private UUID studentId;
    private UUID actorId;

    @BeforeEach
    void setUp() {
        service = new AuthorizationRecordService(
                authorizationRecordRepository,
                operationPlanRepository,
                bookingRepository,
                bookingRosterStudentRepository,
                schoolRepresentativeProfileRepository,
                jdbcTemplate,
                new ObjectMapper());
        planId = UUID.randomUUID();
        bookingId = UUID.randomUUID();
        studentId = UUID.randomUUID();
        actorId = UUID.randomUUID();
    }

    @Test
    void recordByStaff_writesFaceRecordAndSyncsParentLink() {
        OperationPlan plan = new OperationPlan();
        plan.setId(planId);
        plan.setBookingId(bookingId);
        Booking booking = new Booking();
        booking.setId(bookingId);
        booking.setChannel(BookingChannel.ONLINE);
        booking.setSchoolRepresentativeProfileId(UUID.randomUUID());

        when(operationPlanRepository.findById(planId)).thenReturn(java.util.Optional.of(plan));
        when(bookingRepository.findById(bookingId)).thenReturn(java.util.Optional.of(booking));
        var schoolRep = new com.ventourkids.features.identity.entity.SchoolRepresentativeProfile();
        schoolRep.setAccount(new com.ventourkids.features.identity.entity.Account());
        when(schoolRepresentativeProfileRepository.findById(any())).thenReturn(java.util.Optional.of(schoolRep));
        when(bookingRosterStudentRepository.existsById(studentId)).thenReturn(true);
        when(bookingRosterStudentRepository.existsByIdAndOperationPlan_Id(studentId, planId)).thenReturn(true);
        when(authorizationRecordRepository.save(any(AuthorizationRecord.class))).thenAnswer(inv -> inv.getArgument(0));

        RecordAuthorizationsRequest request = new RecordAuthorizationsRequest();
        RecordAuthorizationsRequest.Item item = new RecordAuthorizationsRequest.Item();
        item.setRosterStudentId(studentId);
        item.setScope("FACE_ATTENDANCE");
        item.setAuthorized(true);
        request.setRecords(List.of(item));
        request.setConfirmationNote("Giấy lớp 3A");

        List<AuthorizationRecordResponse> result = service.recordByStaff(planId, actorId, request);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).authorized()).isTrue();
        assertThat(result.get(0).confirmationChannel()).isEqualTo(AuthorizationRecord.CHANNEL_PHONE_PROXY);

        ArgumentCaptor<AuthorizationRecord> captor = ArgumentCaptor.forClass(AuthorizationRecord.class);
        verify(authorizationRecordRepository).save(captor.capture());
        assertThat(captor.getValue().getScope()).isEqualTo(AuthorizationScope.FACE_ATTENDANCE);
        assertThat(captor.getValue().getConfirmationNote()).isEqualTo("Giấy lớp 3A");

        verify(jdbcTemplate).update(any(String.class), any(String.class), eq(planId), eq(studentId));
    }

    @Test
    void recordByStaff_offlineWithoutPhoneAttestation_rejected() {
        OperationPlan plan = new OperationPlan();
        plan.setId(planId);
        plan.setBookingId(bookingId);
        Booking booking = new Booking();
        booking.setId(bookingId);
        booking.setChannel(BookingChannel.OFFLINE);

        when(operationPlanRepository.findById(planId)).thenReturn(java.util.Optional.of(plan));
        when(bookingRepository.findById(bookingId)).thenReturn(java.util.Optional.of(booking));

        RecordAuthorizationsRequest request = new RecordAuthorizationsRequest();
        RecordAuthorizationsRequest.Item item = new RecordAuthorizationsRequest.Item();
        item.setRosterStudentId(studentId);
        item.setScope("FACE_ATTENDANCE");
        item.setAuthorized(true);
        request.setRecords(List.of(item));

        assertThatThrownBy(() -> service.recordByStaff(planId, actorId, request))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getCode())
                .isEqualTo("AUTHZ_PHONE_PROXY_REQUIRED");
    }

    @Test
    void recordBySchool_offline_rejected() {
        OperationPlan plan = new OperationPlan();
        plan.setId(planId);
        plan.setBookingId(bookingId);
        Booking booking = new Booking();
        booking.setId(bookingId);
        booking.setChannel(BookingChannel.OFFLINE);

        when(operationPlanRepository.findById(planId)).thenReturn(java.util.Optional.of(plan));
        when(bookingRepository.findById(bookingId)).thenReturn(java.util.Optional.of(booking));

        RecordAuthorizationsRequest request = new RecordAuthorizationsRequest();
        RecordAuthorizationsRequest.Item item = new RecordAuthorizationsRequest.Item();
        item.setRosterStudentId(studentId);
        item.setScope("FACE_ATTENDANCE");
        item.setAuthorized(false);
        request.setRecords(List.of(item));

        assertThatThrownBy(() -> service.recordBySchool(planId, actorId, UUID.randomUUID(), request))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getCode())
                .isEqualTo("AUTHZ_OFFLINE_USE_PROXY");
    }
}
