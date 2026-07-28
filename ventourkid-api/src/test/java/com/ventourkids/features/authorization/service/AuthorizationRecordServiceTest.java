package com.ventourkids.features.authorization.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.authorization.dto.AuthorizationRecordItemRequest;
import com.ventourkids.features.authorization.dto.AuthorizationRecordResponse;
import com.ventourkids.features.authorization.dto.RecordAuthorizationsRequest;
import com.ventourkids.features.authorization.entity.AuthorizationRecord;
import com.ventourkids.features.authorization.entity.AuthorizationScope;
import com.ventourkids.features.authorization.repository.AuthorizationRecordRepository;
import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.entity.BookingChannel;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.entity.School;
import com.ventourkids.features.identity.entity.SchoolRepresentativeProfile;
import com.ventourkids.features.identity.repository.SchoolRepresentativeProfileRepository;
import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthorizationRecordServiceTest {

    @Mock
    private AuthorizationRecordRepository authorizationRecordRepository;
    @Mock
    private OperationPlanRepository operationPlanRepository;
    @Mock
    private BookingRepository bookingRepository;
    @Mock
    private BookingRosterStudentRepository bookingRosterStudentRepository;
    @Mock
    private SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository;

    private AuthorizationRecordService service;

    private UUID planId;
    private UUID bookingId;
    private UUID schoolId;
    private UUID studentId;
    private UUID actorId;
    private OperationPlan plan;
    private Booking booking;

    @BeforeEach
    void setUp() {
        service = new AuthorizationRecordService(
                authorizationRecordRepository,
                operationPlanRepository,
                bookingRepository,
                bookingRosterStudentRepository,
                schoolRepresentativeProfileRepository);

        planId = UUID.randomUUID();
        bookingId = UUID.randomUUID();
        schoolId = UUID.randomUUID();
        studentId = UUID.randomUUID();
        actorId = UUID.randomUUID();

        plan = new OperationPlan();
        plan.setId(planId);
        plan.setBookingId(bookingId);

        booking = new Booking();
        booking.setId(bookingId);
        booking.setSchoolId(schoolId);
        booking.setChannel(BookingChannel.ONLINE);

        when(operationPlanRepository.findById(planId)).thenReturn(Optional.of(plan));
        when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
    }

    @Test
    void recordBySchoolRep_rejectsOfflineBooking() {
        booking.setChannel(BookingChannel.OFFLINE);
        UUID schoolRepProfileId = UUID.randomUUID();

        AppException ex = assertThrows(AppException.class, () ->
                service.recordBySchoolRep(planId, schoolRepProfileId, actorId, emptyRequest()));

        assertThat(ex.getCode()).isEqualTo("AUTHZ_OFFLINE_USE_PROXY");
        verify(authorizationRecordRepository, never()).save(any());
    }

    @Test
    void recordByStaff_offlineRequiresPhoneAttestation() {
        booking.setChannel(BookingChannel.OFFLINE);

        AppException ex = assertThrows(AppException.class, () ->
                service.recordByStaff(planId, actorId, request(false)));

        assertThat(ex.getCode()).isEqualTo("AUTHZ_PHONE_ATTESTATION_REQUIRED");
    }

    @Test
    void recordByStaff_offlinePersistsPhoneProxyChannel() {
        booking.setChannel(BookingChannel.OFFLINE);
        stubStudentInPlan();
        when(authorizationRecordRepository.save(any(AuthorizationRecord.class))).thenAnswer(inv -> {
            AuthorizationRecord row = inv.getArgument(0);
            if (row.getId() == null) {
                row.setId(UUID.randomUUID());
            }
            return row;
        });

        List<AuthorizationRecordResponse> out = service.recordByStaff(planId, actorId, request(true));

        assertThat(out).hasSize(1);
        ArgumentCaptor<AuthorizationRecord> captor = ArgumentCaptor.forClass(AuthorizationRecord.class);
        verify(authorizationRecordRepository).save(captor.capture());
        assertThat(captor.getValue().getConfirmationChannel())
                .isEqualTo(AuthorizationRecord.CHANNEL_PHONE_PROXY);
        assertThat(captor.getValue().isAuthorized()).isTrue();
        verify(authorizationRecordRepository).supersedeActive(
                eq(planId), eq(studentId), eq(AuthorizationScope.FACE_ATTENDANCE), any());
    }

    @Test
    void recordBySchoolRep_persistsSchoolOnline() {
        UUID schoolRepProfileId = UUID.randomUUID();
        School school = new School();
        school.setId(schoolId);
        SchoolRepresentativeProfile profile = new SchoolRepresentativeProfile();
        profile.setId(schoolRepProfileId);
        profile.setSchool(school);
        Account account = new Account();
        account.setId(actorId);
        profile.setAccount(account);

        when(schoolRepresentativeProfileRepository.findById(schoolRepProfileId))
                .thenReturn(Optional.of(profile));
        stubStudentInPlan();
        when(authorizationRecordRepository.save(any(AuthorizationRecord.class))).thenAnswer(inv -> {
            AuthorizationRecord row = inv.getArgument(0);
            if (row.getId() == null) {
                row.setId(UUID.randomUUID());
            }
            return row;
        });

        List<AuthorizationRecordResponse> out = service.recordBySchoolRep(
                planId, schoolRepProfileId, actorId, request(null));

        assertThat(out).hasSize(1);
        ArgumentCaptor<AuthorizationRecord> captor = ArgumentCaptor.forClass(AuthorizationRecord.class);
        verify(authorizationRecordRepository).save(captor.capture());
        assertThat(captor.getValue().getConfirmationChannel())
                .isEqualTo(AuthorizationRecord.CHANNEL_SCHOOL_ONLINE);
    }

    private void stubStudentInPlan() {
        BookingRosterStudent student = org.mockito.Mockito.mock(BookingRosterStudent.class);
        when(student.getOperationPlanId()).thenReturn(planId);
        when(bookingRosterStudentRepository.findById(studentId)).thenReturn(Optional.of(student));
    }

    private RecordAuthorizationsRequest emptyRequest() {
        return new RecordAuthorizationsRequest(List.of(), null, null, null, null);
    }

    private RecordAuthorizationsRequest request(Boolean phone) {
        return new RecordAuthorizationsRequest(
                List.of(new AuthorizationRecordItemRequest(
                        studentId, AuthorizationScope.FACE_ATTENDANCE, true)),
                phone,
                "note",
                null,
                null);
    }
}
