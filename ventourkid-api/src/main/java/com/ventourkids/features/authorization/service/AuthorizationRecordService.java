package com.ventourkids.features.authorization.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.authorization.dto.AuthorizationRecordResponse;
import com.ventourkids.features.authorization.entity.AuthorizationRecord;
import com.ventourkids.features.authorization.entity.AuthorizationScope;
import com.ventourkids.features.authorization.repository.AuthorizationRecordRepository;
import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.entity.BookingChannel;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.identity.entity.SchoolRepresentativeProfile;
import com.ventourkids.features.identity.repository.SchoolRepresentativeProfileRepository;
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
import java.util.Map;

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

        Map<String, Object> proof = new java.util.LinkedHashMap<>();
        proof.put("verificationMethod", "PARENT_MOBILE_FACE_ENROLLMENT");
        proof.put("verifiedAt", now.toString());
        if (StringUtils.hasText(confirmationNote)) {
            proof.put("confirmationNote", confirmationNote.trim());
        }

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
        row.setConsentProof(proof);
        return toResponse(authorizationRecordRepository.save(row));
    }

    /** Parent-only batch; OTP is verified by the consent-link flow before this method is called. */
    @Transactional
    public List<AuthorizationRecordResponse> recordParentTripConsents(UUID planId, UUID studentId,
            UUID parentAccountId, String noticeVersion, Map<String, Boolean> scopes) {
        return recordParentTripConsents(planId, studentId, parentAccountId, noticeVersion, scopes, Map.of());
    }

    @Transactional
    public List<AuthorizationRecordResponse> recordParentTripConsents(UUID planId, UUID studentId,
            UUID parentAccountId, String noticeVersion, Map<String, Boolean> scopes, Map<String, Object> proofExtra) {
        OperationPlan plan = requirePlan(planId);
        assertStudentsInPlan(planId, Set.of(studentId));
        List<AuthorizationRecordResponse> result = new ArrayList<>();
        Instant confirmedAt = Instant.now();
        Map<String, Object> proof = new java.util.LinkedHashMap<>(proofExtra);
        proof.put("noticeVersion", noticeVersion);
        proof.put("verificationMethod", "SMS_OTP");
        proof.put("verifiedAt", confirmedAt.toString());
        // Only FACE_ATTENDANCE is parental opt-in. GPS/media/livestream are mandatory tour terms.
        AuthorizationScope scope = AuthorizationScope.FACE_ATTENDANCE;
        boolean authorized = Boolean.TRUE.equals(scopes.get(scope.name()));
        proof.putIfAbsent("acceptedMandatoryTerms", true);
        authorizationRecordRepository.supersedeActive(planId, studentId, scope, Instant.now());
        AuthorizationRecord row = new AuthorizationRecord();
        row.setOperationPlanId(planId);
        row.setRosterStudentId(studentId);
        row.setScope(scope);
        row.setAuthorized(authorized);
        row.setConfirmationChannel(AuthorizationRecord.CHANNEL_PARENT_ONLINE);
        row.setReason(authorized
                ? "Parent granted face attendance consent, notice version " + noticeVersion
                : "Parent declined face attendance consent, notice version " + noticeVersion);
        row.setConfirmedBy(parentAccountId);
        row.setConfirmedAt(confirmedAt);
        row.setConsentProof(proof);
        result.add(toResponse(authorizationRecordRepository.save(row)));
        // Surface schema/constraint failures before the public OTP is consumed by the caller.
        authorizationRecordRepository.flush();
        return result;
    }


    private void assertStudentsInPlan(UUID planId, Set<UUID> studentIds) {
        for (UUID studentId : studentIds) {
            if (!bookingRosterStudentRepository.existsById(studentId)) {
                throw new AppException("AUTHZ_STUDENT_NOT_FOUND",
                        "Roster student not found: " + studentId, HttpStatus.NOT_FOUND);
            }
            if (!bookingRosterStudentRepository.existsByIdAndOperationPlan_Id(studentId, planId)) {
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
