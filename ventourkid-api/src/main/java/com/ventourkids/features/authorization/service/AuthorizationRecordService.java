package com.ventourkids.features.authorization.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.authorization.dto.AuthorizationRecordResponse;
import com.ventourkids.features.authorization.entity.AuthorizationRecord;
import com.ventourkids.features.authorization.entity.AuthorizationScope;
import com.ventourkids.features.authorization.repository.AuthorizationRecordRepository;
import com.ventourkids.features.authorization.repository.ConsentJdbcRepository;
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
    private final ConsentJdbcRepository consentJdbcRepository;
    private final ObjectMapper objectMapper;

    public AuthorizationRecordService(
            AuthorizationRecordRepository authorizationRecordRepository,
            OperationPlanRepository operationPlanRepository,
            BookingRosterStudentRepository bookingRosterStudentRepository,
            ConsentJdbcRepository consentJdbcRepository,
            ObjectMapper objectMapper) {
        this.authorizationRecordRepository = authorizationRecordRepository;
        this.operationPlanRepository = operationPlanRepository;
        this.bookingRosterStudentRepository = bookingRosterStudentRepository;
        this.consentJdbcRepository = consentJdbcRepository;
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
        AuthorizationRecordResponse response = toResponse(authorizationRecordRepository.save(row));
        syncParentLinkConsentStatus(plan.getId(), rosterStudentId, authorized, now);
        return response;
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
        syncParentLinkConsentStatus(planId, studentId, authorized, confirmedAt);
        return result;
    }

    /**
     * Keep school/ops consent list in sync with authorization_records when parents respond
     * via mobile (attrs were previously only updated on the public email-link submit path).
     */
    private void syncParentLinkConsentStatus(
            UUID planId, UUID rosterStudentId, boolean authorized, Instant respondedAt) {
        Map<String, Object> patch = new LinkedHashMap<>();
        patch.put("consentStatus", authorized ? "CONFIRMED" : "DECLINED");
        patch.put("consentRespondedAt", respondedAt.toString());
        if (authorized) {
            patch.put("consentDeclineReason", null);
        }
        try {
            consentJdbcRepository.patchActiveTripLinkAttrs(
                    planId, rosterStudentId, objectMapper.writeValueAsString(patch));
        } catch (Exception e) {
            throw new IllegalStateException("Failed to sync parent_links consent status", e);
        }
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
