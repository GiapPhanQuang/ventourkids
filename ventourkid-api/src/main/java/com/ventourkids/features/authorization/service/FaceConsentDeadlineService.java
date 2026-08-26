package com.ventourkids.features.authorization.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.authorization.entity.AuthorizationRecord;
import com.ventourkids.features.authorization.entity.AuthorizationScope;
import com.ventourkids.features.authorization.repository.AuthorizationRecordRepository;
import com.ventourkids.features.authorization.repository.ConsentJdbcRepository;
import com.ventourkids.features.authorization.repository.ConsentJdbcRepository.OverdueStudentRow;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * When a plan's FACE consent package deadline has passed and an ACTIVE student still has
 * {@code parent_links.attrs.consentStatus = PENDING} on the latest send, record an explicit
 * decline (default-deny). Already-granted FACE consent is never overwritten.
 * GPS / media / livestream remain mandatory tour terms and are not written here.
 */
@Service
public class FaceConsentDeadlineService {

    private static final Logger log = LoggerFactory.getLogger(FaceConsentDeadlineService.class);

    private final ConsentJdbcRepository consentJdbcRepository;
    private final AuthorizationRecordRepository authorizationRecordRepository;
    private final ObjectMapper objectMapper;

    public FaceConsentDeadlineService(
            ConsentJdbcRepository consentJdbcRepository,
            AuthorizationRecordRepository authorizationRecordRepository,
            ObjectMapper objectMapper) {
        this.consentJdbcRepository = consentJdbcRepository;
        this.authorizationRecordRepository = authorizationRecordRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public int autoDeclineOverdueFaceConsents() {
        Instant now = Instant.now();
        List<OverdueStudentRow> overdue = consentJdbcRepository.findOverduePendingFaceConsentStudents();
        int inserted = 0;
        for (OverdueStudentRow row : overdue) {
            if (authorizationRecordRepository.isAuthorized(
                    row.planId(), row.rosterStudentId(), AuthorizationScope.FACE_ATTENDANCE)) {
                continue;
            }
            // Supersede every non-superseded row (handles duplicate ACTIVE rows safely).
            authorizationRecordRepository.supersedeActive(
                    row.planId(), row.rosterStudentId(), AuthorizationScope.FACE_ATTENDANCE, now);
            AuthorizationRecord record = new AuthorizationRecord();
            record.setOperationPlanId(row.planId());
            record.setRosterStudentId(row.rosterStudentId());
            record.setScope(AuthorizationScope.FACE_ATTENDANCE);
            record.setAuthorized(false);
            record.setConfirmationChannel(AuthorizationRecord.CHANNEL_DEADLINE_TIMEOUT);
            record.setReason("Parent did not respond to FACE_ATTENDANCE consent before package deadline; default decline");
            record.setConfirmationNote("Auto-declined after consent deadline");
            record.setConfirmedBy(null);
            record.setConfirmedAt(now);
            Map<String, Object> proof = new LinkedHashMap<>();
            proof.put("verificationMethod", "DEADLINE_TIMEOUT");
            proof.put("verifiedAt", now.toString());
            if (row.deadlineAt() != null) {
                proof.put("deadlineAt", row.deadlineAt().toString());
            }
            record.setConsentProof(proof);
            authorizationRecordRepository.save(record);
            syncParentLinkDeclined(row.planId(), row.rosterStudentId(), now);
            inserted++;
        }
        if (inserted > 0) {
            log.info("FACE consent deadline: auto-declined {} student(s)", inserted);
        } else {
            log.debug("FACE consent deadline: nothing to auto-decline");
        }
        return inserted;
    }

    private void syncParentLinkDeclined(UUID planId, UUID rosterStudentId, Instant respondedAt) {
        Map<String, Object> patch = new LinkedHashMap<>();
        patch.put("consentStatus", "DECLINED");
        patch.put("consentRespondedAt", respondedAt.toString());
        patch.put("consentDeclineReason", "DEADLINE_TIMEOUT");
        try {
            String json = objectMapper.writeValueAsString(patch);
            consentJdbcRepository.patchPendingTripLinkAttrs(planId, rosterStudentId, json);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to sync parent_links after deadline decline", e);
        }
    }
}
