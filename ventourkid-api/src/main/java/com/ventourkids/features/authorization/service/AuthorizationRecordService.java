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
import com.ventourkids.features.identity.entity.SchoolRepresentativeProfile;
import com.ventourkids.features.identity.repository.SchoolRepresentativeProfileRepository;
import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class AuthorizationRecordService {

    private final AuthorizationRecordRepository authorizationRecordRepository;
    private final OperationPlanRepository operationPlanRepository;
    private final BookingRepository bookingRepository;
    private final BookingRosterStudentRepository bookingRosterStudentRepository;
    private final SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository;

    public AuthorizationRecordService(
            AuthorizationRecordRepository authorizationRecordRepository,
            OperationPlanRepository operationPlanRepository,
            BookingRepository bookingRepository,
            BookingRosterStudentRepository bookingRosterStudentRepository,
            SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository) {
        this.authorizationRecordRepository = authorizationRecordRepository;
        this.operationPlanRepository = operationPlanRepository;
        this.bookingRepository = bookingRepository;
        this.bookingRosterStudentRepository = bookingRosterStudentRepository;
        this.schoolRepresentativeProfileRepository = schoolRepresentativeProfileRepository;
    }

    @Transactional(readOnly = true)
    public List<AuthorizationRecordResponse> listActive(UUID operationPlanId, UUID rosterStudentId) {
        requirePlan(operationPlanId);
        List<AuthorizationRecord> rows = rosterStudentId == null
                ? authorizationRecordRepository.findAllActiveByPlan(operationPlanId)
                : authorizationRecordRepository.findActiveByPlanAndStudent(operationPlanId, rosterStudentId);
        return rows.stream().map(this::toResponse).toList();
    }

    /**
     * School Rep (ONLINE) records authorizations for their school's plan.
     */
    @Transactional
    public List<AuthorizationRecordResponse> recordBySchoolRep(
            UUID operationPlanId,
            UUID schoolRepProfileId,
            UUID actorAccountId,
            RecordAuthorizationsRequest request) {
        OperationPlan plan = requirePlan(operationPlanId);
        Booking booking = requireBooking(plan.getBookingId());
        if (booking.getChannel() == BookingChannel.OFFLINE) {
            throw new AppException("AUTHZ_OFFLINE_USE_PROXY",
                    "OFFLINE bookings: Ops/Sale must record authorizations with phone attestation",
                    HttpStatus.CONFLICT);
        }
        SchoolRepresentativeProfile profile = schoolRepresentativeProfileRepository.findById(schoolRepProfileId)
                .orElseThrow(() -> new AppException("AUTHZ_SCHOOL_REP_NOT_FOUND",
                        "School representative profile not found", HttpStatus.NOT_FOUND));
        if (profile.getSchool() == null || booking.getSchoolId() == null
                || !booking.getSchoolId().equals(profile.getSchool().getId())) {
            throw new AppException("AUTHZ_FORBIDDEN",
                    "Not authorized to record authorizations for this booking", HttpStatus.FORBIDDEN);
        }
        return persistBatch(plan, request, actorAccountId, AuthorizationRecord.CHANNEL_SCHOOL_ONLINE, false);
    }

    /**
     * Ops/TM/Sales records authorizations. OFFLINE / unmanaged School Rep requires phone attestation.
     */
    @Transactional
    public List<AuthorizationRecordResponse> recordByStaff(
            UUID operationPlanId,
            UUID actorAccountId,
            RecordAuthorizationsRequest request) {
        OperationPlan plan = requirePlan(operationPlanId);
        Booking booking = requireBooking(plan.getBookingId());
        boolean needsPhoneProxy = requiresPhoneProxy(booking);
        if (needsPhoneProxy) {
            if (request == null || !Boolean.TRUE.equals(request.schoolConfirmedViaPhone())) {
                throw new AppException("AUTHZ_PHONE_ATTESTATION_REQUIRED",
                        "OFFLINE / unmanaged school requires schoolConfirmedViaPhone=true",
                        HttpStatus.CONFLICT);
            }
        }
        String channel = needsPhoneProxy
                ? AuthorizationRecord.CHANNEL_PHONE_PROXY
                : AuthorizationRecord.CHANNEL_SCHOOL_ONLINE;
        // Staff recording for ONLINE school still allowed (ops assist); channel SCHOOL_ONLINE if school
        // already uses web — prefer PHONE_PROXY only when attestation path.
        if (!needsPhoneProxy && Boolean.TRUE.equals(request != null ? request.schoolConfirmedViaPhone() : null)) {
            channel = AuthorizationRecord.CHANNEL_PHONE_PROXY;
        }
        return persistBatch(plan, request, actorAccountId, channel, needsPhoneProxy);
    }

    @Transactional
    public AuthorizationRecordResponse recordParentFaceConsent(
            UUID operationPlanId,
            UUID rosterStudentId,
            UUID parentAccountId,
            boolean authorized,
            String confirmationNote) {
        OperationPlan plan = requirePlan(operationPlanId);
        assertStudentsInPlan(plan.getId(), Set.of(rosterStudentId));

        Instant now = Instant.now();
        authorizationRecordRepository.supersedeActive(
                plan.getId(), rosterStudentId, AuthorizationScope.FACE_ATTENDANCE, now);

        AuthorizationRecord row = new AuthorizationRecord();
        row.setOperationPlanId(plan.getId());
        row.setRosterStudentId(rosterStudentId);
        row.setScope(AuthorizationScope.FACE_ATTENDANCE);
        row.setAuthorized(authorized);
        row.setConfirmationChannel(AuthorizationRecord.CHANNEL_PARENT_ONLINE);
        row.setConfirmationNote(StringUtils.hasText(confirmationNote) ? confirmationNote.trim() : null);
        row.setReason(authorized
                ? "Parent granted face attendance enrollment in mobile app"
                : "Parent revoked face attendance enrollment in mobile app");
        row.setConfirmedBy(parentAccountId);
        row.setConfirmedAt(now);
        return toResponse(authorizationRecordRepository.save(row));
    }

    private List<AuthorizationRecordResponse> persistBatch(
            OperationPlan plan,
            RecordAuthorizationsRequest request,
            UUID actorAccountId,
            String channel,
            boolean requireNotePreferred) {
        if (request == null || request.records() == null || request.records().isEmpty()) {
            throw new AppException("AUTHZ_EMPTY", "records must not be empty", HttpStatus.BAD_REQUEST);
        }
        Instant now = Instant.now();
        String note = StringUtils.hasText(request.confirmationNote()) ? request.confirmationNote().trim() : null;
        String reason = StringUtils.hasText(request.reason()) ? request.reason().trim() : null;
        if (AuthorizationRecord.CHANNEL_PHONE_PROXY.equals(channel) && requireNotePreferred && note == null) {
            // note optional per Wave B pattern — keep optional
        }

        Set<UUID> studentIds = new HashSet<>();
        for (AuthorizationRecordItemRequest item : request.records()) {
            studentIds.add(item.rosterStudentId());
        }
        assertStudentsInPlan(plan.getId(), studentIds);

        List<AuthorizationRecordResponse> out = new ArrayList<>();
        for (AuthorizationRecordItemRequest item : request.records()) {
            authorizationRecordRepository.supersedeActive(
                    plan.getId(), item.rosterStudentId(), item.scope(), now);

            AuthorizationRecord row = new AuthorizationRecord();
            row.setOperationPlanId(plan.getId());
            row.setRosterStudentId(item.rosterStudentId());
            row.setScope(item.scope());
            row.setAuthorized(Boolean.TRUE.equals(item.authorized()));
            row.setConfirmationChannel(channel);
            row.setConfirmationNote(note);
            row.setReason(reason);
            row.setEvidenceDocumentId(request.evidenceDocumentId());
            row.setConfirmedBy(actorAccountId);
            row.setConfirmedAt(now);
            AuthorizationRecord saved = authorizationRecordRepository.save(row);
            out.add(toResponse(saved));
        }
        return out;
    }

    private void assertStudentsInPlan(UUID planId, Set<UUID> studentIds) {
        for (UUID studentId : studentIds) {
            BookingRosterStudent student = bookingRosterStudentRepository.findById(studentId)
                    .orElseThrow(() -> new AppException("AUTHZ_STUDENT_NOT_FOUND",
                            "Roster student not found: " + studentId, HttpStatus.NOT_FOUND));
            if (student.getOperationPlanId() == null || !planId.equals(student.getOperationPlanId())) {
                throw new AppException("AUTHZ_STUDENT_NOT_IN_PLAN",
                        "Roster student does not belong to this operation plan",
                        HttpStatus.UNPROCESSABLE_ENTITY);
            }
        }
    }

    private boolean requiresPhoneProxy(Booking booking) {
        if (booking.getChannel() == BookingChannel.OFFLINE) {
            return true;
        }
        UUID schoolRepId = booking.getSchoolRepresentativeProfileId();
        if (schoolRepId == null) {
            return true;
        }
        return schoolRepresentativeProfileRepository.findById(schoolRepId)
                .map(p -> p.getAccount() == null)
                .orElse(true);
    }

    private OperationPlan requirePlan(UUID planId) {
        return operationPlanRepository.findById(planId)
                .orElseThrow(() -> new AppException("OPPLAN_NOT_FOUND",
                        "Operation plan not found", HttpStatus.NOT_FOUND));
    }

    private Booking requireBooking(UUID bookingId) {
        return bookingRepository.findById(bookingId)
                .orElseThrow(() -> new AppException("AUTHZ_BOOKING_NOT_FOUND",
                        "Booking not found for operation plan", HttpStatus.NOT_FOUND));
    }

    private AuthorizationRecordResponse toResponse(AuthorizationRecord r) {
        return new AuthorizationRecordResponse(
                r.getId(),
                r.getOperationPlanId(),
                r.getRosterStudentId(),
                r.getScope(),
                r.isAuthorized(),
                r.getConfirmationChannel(),
                r.getConfirmationNote(),
                r.getReason(),
                r.getEvidenceDocumentId(),
                r.getConfirmedBy(),
                r.getConfirmedAt());
    }
}
