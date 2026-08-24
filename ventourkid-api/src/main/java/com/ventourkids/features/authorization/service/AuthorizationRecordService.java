package com.ventourkids.features.authorization.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.authorization.dto.AuthorizationRecordResponse;
import com.ventourkids.features.authorization.dto.RecordAuthorizationsRequest;
import com.ventourkids.features.authorization.entity.AuthorizationRecord;
import com.ventourkids.features.authorization.entity.AuthorizationScope;
import com.ventourkids.features.authorization.repository.AuthorizationRecordRepository;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class AuthorizationRecordService {

    private final AuthorizationRecordRepository authorizationRecordRepository;
    private final OperationPlanRepository operationPlanRepository;
    private final BookingRosterStudentRepository bookingRosterStudentRepository;

    public AuthorizationRecordService(
            AuthorizationRecordRepository authorizationRecordRepository,
            OperationPlanRepository operationPlanRepository,
            BookingRosterStudentRepository bookingRosterStudentRepository) {
        this.authorizationRecordRepository = authorizationRecordRepository;
        this.operationPlanRepository = operationPlanRepository;
        this.bookingRosterStudentRepository = bookingRosterStudentRepository;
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
     * Paper / Ops / school FACE consent recording is retired.
     * Consent is parent-link or deadline auto-decline only.
     * LEGACY (SRS audit 2026-08-15): removed from use case list as UC-94 "Record Staff
     * Authorization" — both write paths below unconditionally throw. Only the read (list)
     * endpoint on AuthorizationRecordController remains live.
     */
    @Transactional
    public List<AuthorizationRecordResponse> recordByStaff(
            UUID operationPlanId, UUID actorAccountId, RecordAuthorizationsRequest request) {
        throw paperConsentDisabled();
    }

    @Transactional
    public List<AuthorizationRecordResponse> recordBySchool(
            UUID operationPlanId,
            UUID actorAccountId,
            UUID schoolRepresentativeProfileId,
            RecordAuthorizationsRequest request) {
        throw paperConsentDisabled();
    }

    private static AppException paperConsentDisabled() {
        return new AppException(
                "AUTHZ_PAPER_DISABLED",
                "Ghi ủy quyền giấy đã tắt. Đồng thuận khuôn mặt chỉ qua link phụ huynh hoặc tự từ chối khi hết hạn.",
                HttpStatus.GONE);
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
        proof.put("verificationMethod", "EMAIL_OTP");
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

    private OperationPlan requirePlan(UUID planId) {
        return operationPlanRepository.findById(planId)
                .orElseThrow(() -> new AppException("OPPLAN_NOT_FOUND",
                        "Operation plan not found", HttpStatus.NOT_FOUND));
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
