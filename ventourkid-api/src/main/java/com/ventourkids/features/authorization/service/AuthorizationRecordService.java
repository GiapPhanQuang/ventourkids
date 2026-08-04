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
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class AuthorizationRecordService {

    private final AuthorizationRecordRepository authorizationRecordRepository;
    private final OperationPlanRepository operationPlanRepository;
    private final BookingRepository bookingRepository;
    private final BookingRosterStudentRepository bookingRosterStudentRepository;
    private final SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public AuthorizationRecordService(
            AuthorizationRecordRepository authorizationRecordRepository,
            OperationPlanRepository operationPlanRepository,
            BookingRepository bookingRepository,
            BookingRosterStudentRepository bookingRosterStudentRepository,
            SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository,
            JdbcTemplate jdbcTemplate,
            ObjectMapper objectMapper) {
        this.authorizationRecordRepository = authorizationRecordRepository;
        this.operationPlanRepository = operationPlanRepository;
        this.bookingRepository = bookingRepository;
        this.bookingRosterStudentRepository = bookingRosterStudentRepository;
        this.schoolRepresentativeProfileRepository = schoolRepresentativeProfileRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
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
    public List<AuthorizationRecordResponse> recordByStaff(
            UUID operationPlanId, UUID actorAccountId, RecordAuthorizationsRequest request) {
        OperationPlan plan = requirePlan(operationPlanId);
        Booking booking = requireBooking(plan.getBookingId());
        boolean needsPhone = requiresPhoneProxy(booking);
        if (needsPhone && !Boolean.TRUE.equals(request.getSchoolConfirmedViaPhone())) {
            throw new AppException("AUTHZ_PHONE_PROXY_REQUIRED",
                    "OFFLINE / unmanaged school contact requires schoolConfirmedViaPhone=true",
                    HttpStatus.UNPROCESSABLE_ENTITY);
        }
        return writeBatch(
                plan.getId(),
                actorAccountId,
                request,
                AuthorizationRecord.CHANNEL_PHONE_PROXY,
                needsPhone ? "PHONE_PROXY" : "STAFF_PAPER");
    }

    @Transactional
    public List<AuthorizationRecordResponse> recordBySchool(
            UUID operationPlanId,
            UUID actorAccountId,
            UUID schoolRepresentativeProfileId,
            RecordAuthorizationsRequest request) {
        OperationPlan plan = requirePlan(operationPlanId);
        Booking booking = requireBooking(plan.getBookingId());
        if (booking.getChannel() == BookingChannel.OFFLINE) {
            throw new AppException("AUTHZ_OFFLINE_USE_PROXY",
                    "OFFLINE bookings must record authorizations via Sales/Ops with phone attestation",
                    HttpStatus.UNPROCESSABLE_ENTITY);
        }
        assertSchoolOwnsPlan(plan.getId(), schoolRepresentativeProfileId);
        return writeBatch(
                plan.getId(),
                actorAccountId,
                request,
                AuthorizationRecord.CHANNEL_SCHOOL_ONLINE,
                "SCHOOL_PAPER");
    }

    private List<AuthorizationRecordResponse> writeBatch(
            UUID planId,
            UUID actorAccountId,
            RecordAuthorizationsRequest request,
            String channel,
            String verificationMethod) {
        if (request.getRecords() == null || request.getRecords().isEmpty()) {
            throw new AppException("AUTHZ_RECORDS_EMPTY", "At least one authorization record is required",
                    HttpStatus.BAD_REQUEST);
        }
        Set<UUID> studentIds = new HashSet<>();
        for (RecordAuthorizationsRequest.Item item : request.getRecords()) {
            if (item.getRosterStudentId() == null) {
                throw new AppException("AUTHZ_STUDENT_REQUIRED", "rosterStudentId is required",
                        HttpStatus.BAD_REQUEST);
            }
            if (!AuthorizationScope.FACE_ATTENDANCE.name().equals(item.getScope())) {
                throw new AppException("AUTHZ_SCOPE_INVALID",
                        "Only FACE_ATTENDANCE may be recorded as parental opt-in",
                        HttpStatus.BAD_REQUEST);
            }
            studentIds.add(item.getRosterStudentId());
        }
        assertStudentsInPlan(planId, studentIds);

        Instant now = Instant.now();
        String note = StringUtils.hasText(request.getConfirmationNote())
                ? request.getConfirmationNote().trim()
                : null;
        List<AuthorizationRecordResponse> result = new ArrayList<>();

        for (RecordAuthorizationsRequest.Item item : request.getRecords()) {
            UUID studentId = item.getRosterStudentId();
            boolean authorized = item.isAuthorized();
            authorizationRecordRepository.supersedeActive(
                    planId, studentId, AuthorizationScope.FACE_ATTENDANCE, now);

            Map<String, Object> proof = new LinkedHashMap<>();
            proof.put("verificationMethod", verificationMethod);
            proof.put("verifiedAt", now.toString());
            if (note != null) {
                proof.put("confirmationNote", note);
            }
            if (Boolean.TRUE.equals(request.getSchoolConfirmedViaPhone())) {
                proof.put("schoolConfirmedViaPhone", true);
            }

            AuthorizationRecord row = new AuthorizationRecord();
            row.setOperationPlanId(planId);
            row.setRosterStudentId(studentId);
            row.setScope(AuthorizationScope.FACE_ATTENDANCE);
            row.setAuthorized(authorized);
            row.setConfirmationChannel(channel);
            row.setConfirmationNote(note);
            row.setReason(authorized
                    ? "Paper/proxy grant of face attendance by " + channel
                    : "Paper/proxy denial of face attendance by " + channel);
            row.setConfirmedBy(actorAccountId);
            row.setConfirmedAt(now);
            row.setConsentProof(proof);
            result.add(toResponse(authorizationRecordRepository.save(row)));

            syncParentLinkConsentStatus(planId, studentId, authorized, now);
        }
        authorizationRecordRepository.flush();
        return result;
    }

    /** Keep ConsentStatusPanel in sync when Ops/school records paper consent. */
    private void syncParentLinkConsentStatus(
            UUID planId, UUID rosterStudentId, boolean authorized, Instant respondedAt) {
        String status = authorized ? "CONFIRMED" : "DECLINED";
        Map<String, Object> patch = new LinkedHashMap<>();
        patch.put("consentStatus", status);
        patch.put("consentRespondedAt", respondedAt.toString());
        try {
            String json = objectMapper.writeValueAsString(patch);
            jdbcTemplate.update("""
                    UPDATE parent_links
                    SET attrs = attrs || CAST(? AS jsonb), updated_at = now()
                    WHERE operation_plan_id = ?
                      AND roster_student_id = ?
                      AND link_type = 'TRIP'
                      AND status = 'ACTIVE'
                    """, json, planId, rosterStudentId);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to sync parent_links consentStatus", e);
        }
    }

    private void assertSchoolOwnsPlan(UUID planId, UUID schoolRepresentativeProfileId) {
        if (schoolRepresentativeProfileId == null) {
            throw new AppException("AUTHZ_SCHOOL_PROFILE_REQUIRED",
                    "School representative profile is required", HttpStatus.FORBIDDEN);
        }
        Boolean allowed = jdbcTemplate.queryForObject("""
                SELECT EXISTS(
                  SELECT 1 FROM operation_plans op
                  JOIN bookings b ON b.id = op.booking_id
                  JOIN school_representative_profiles srp ON srp.school_id = b.school_id
                  WHERE op.id = ? AND srp.id = ?)
                """, Boolean.class, planId, schoolRepresentativeProfileId);
        if (!Boolean.TRUE.equals(allowed)) {
            throw new AppException("AUTHZ_SCHOOL_FORBIDDEN",
                    "Operation plan does not belong to this school", HttpStatus.FORBIDDEN);
        }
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

        Map<String, Object> proof = new LinkedHashMap<>();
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
        requirePlan(planId);
        assertStudentsInPlan(planId, Set.of(studentId));
        List<AuthorizationRecordResponse> result = new ArrayList<>();
        Instant confirmedAt = Instant.now();
        Map<String, Object> proof = new LinkedHashMap<>(proofExtra);
        proof.put("noticeVersion", noticeVersion);
        proof.put("verificationMethod", "SMS_OTP");
        proof.put("verifiedAt", confirmedAt.toString());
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
