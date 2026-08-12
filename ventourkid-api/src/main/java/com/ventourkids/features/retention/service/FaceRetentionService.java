package com.ventourkids.features.retention.service;

import com.ventourkids.features.identity.entity.DocumentMetadata;
import com.ventourkids.features.identity.repository.DocumentMetadataRepository;
import com.ventourkids.features.identity.service.AuditEventService;
import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.integration.kafka.KafkaEventPublisher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Hard-deletes face embeddings + enrollment sample images after tour COMPLETED (24h / FACE_ENROLLMENT).
 */
@Service
public class FaceRetentionService {

    private static final Logger log = LoggerFactory.getLogger(FaceRetentionService.class);

    private final BookingRosterStudentRepository rosterStudentRepository;
    private final DocumentMetadataRepository documentMetadataRepository;
    private final RetentionLegalHoldService legalHoldService;
    private final AuditEventService auditEventService;
    private final KafkaEventPublisher kafkaEventPublisher;
    private final JdbcTemplate jdbcTemplate;
    private final S3Client s3Client;
    private final String bucketName;

    public FaceRetentionService(
            BookingRosterStudentRepository rosterStudentRepository,
            DocumentMetadataRepository documentMetadataRepository,
            RetentionLegalHoldService legalHoldService,
            AuditEventService auditEventService,
            KafkaEventPublisher kafkaEventPublisher,
            JdbcTemplate jdbcTemplate,
            S3Client s3Client,
            @Value("${aws.s3.bucket:${aws.bucket-name:ventourkids-local}}") String bucketName) {
        this.rosterStudentRepository = rosterStudentRepository;
        this.documentMetadataRepository = documentMetadataRepository;
        this.legalHoldService = legalHoldService;
        this.auditEventService = auditEventService;
        this.kafkaEventPublisher = kafkaEventPublisher;
        this.jdbcTemplate = jdbcTemplate;
        this.s3Client = s3Client;
        this.bucketName = bucketName;
    }

    /**
     * Purges face enrollment data for one completed operation plan.
     * Idempotent when no face data remains. Skips when plan has an OPEN incident.
     *
     * @return number of roster students whose face data was purged (0 if skipped / already clean)
     */
    @Transactional
    public int purgeByOperationPlan(UUID planId) {
        if (legalHoldService.hasOpenIncident(planId)) {
            log.info("Skipping face purge for plan {} due to OPEN incident legal hold", planId);
            return 0;
        }

        List<BookingRosterStudent> students = rosterStudentRepository.findByOperationPlan_Id(planId);
        int purgedStudents = 0;
        for (BookingRosterStudent student : students) {
            if (purgeStudentFaceData(student.getId())) {
                purgedStudents++;
            }
        }

        if (purgedStudents == 0) {
            log.debug("Face retention: nothing to purge for plan {}", planId);
            return 0;
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("operationPlanId", planId.toString());
        payload.put("purgedStudents", purgedStudents);
        auditEventService.write(
                "DATA_RETENTION",
                "FACE_ENROLLMENT_PURGED",
                null,
                planId,
                "OPERATION_PLAN",
                "Face enrollment hard-deleted after retention window",
                payload);

        log.info("Face retention purged {} students for plan {}", purgedStudents, planId);
        return purgedStudents;
    }

    private boolean purgeStudentFaceData(UUID rosterStudentId) {
        Set<UUID> documentIds = collectEnrollmentDocumentIds(rosterStudentId);
        int embeddingsDeleted = jdbcTemplate.update(
                "DELETE FROM face_embedding WHERE roster_student_id = ?",
                rosterStudentId);

        if (tableExists("face_enrollment_capture")) {
            jdbcTemplate.update(
                    "DELETE FROM face_enrollment_capture WHERE roster_student_id = ?",
                    rosterStudentId);
        }

        clearRosterProfileImage(rosterStudentId);

        for (UUID documentId : documentIds) {
            deleteStoredObject(documentId);
        }

        if (embeddingsDeleted == 0 && documentIds.isEmpty()) {
            return false;
        }

        Map<String, Object> esPayload = new LinkedHashMap<>();
        esPayload.put("studentId", rosterStudentId.toString());
        esPayload.put("rosterStudentId", rosterStudentId.toString());
        esPayload.put("faceEnrollmentStatus", "NOT_ENROLLED");
        kafkaEventPublisher.publishConsentEvent("CONSENT_FACE_REVOKED", esPayload);
        kafkaEventPublisher.publishElasticsearchSyncEvent("CONSENT_FACE_REVOKED", esPayload);
        return true;
    }

    private Set<UUID> collectEnrollmentDocumentIds(UUID rosterStudentId) {
        Set<UUID> ids = new LinkedHashSet<>();
        if (tableExists("face_enrollment_capture") && columnExists("face_enrollment_capture", "document_metadata_id")) {
            List<UUID> captureDocs = jdbcTemplate.query(
                    """
                    SELECT document_metadata_id
                    FROM face_enrollment_capture
                    WHERE roster_student_id = ?
                      AND document_metadata_id IS NOT NULL
                    """,
                    (rs, rowNum) -> (UUID) rs.getObject("document_metadata_id"),
                    rosterStudentId);
            ids.addAll(captureDocs);
        }
        if (columnExists("booking_roster_students", "profile_image_document_metadata_id")) {
            try {
                UUID profileDoc = jdbcTemplate.queryForObject(
                        """
                        SELECT profile_image_document_metadata_id
                        FROM booking_roster_students
                        WHERE id = ?
                        """,
                        UUID.class,
                        rosterStudentId);
                if (profileDoc != null) {
                    ids.add(profileDoc);
                }
            } catch (EmptyResultDataAccessException ignored) {
                // roster row may have been removed
            }
        }
        return ids;
    }

    private void clearRosterProfileImage(UUID rosterStudentId) {
        List<String> assignments = new ArrayList<>();
        if (columnExists("booking_roster_students", "profile_image_url")) {
            assignments.add("profile_image_url = NULL");
        }
        if (columnExists("booking_roster_students", "profile_image_document_metadata_id")) {
            assignments.add("profile_image_document_metadata_id = NULL");
        }
        if (columnExists("booking_roster_students", "profile_image_uploaded_at")) {
            assignments.add("profile_image_uploaded_at = NULL");
        }
        if (assignments.isEmpty()) {
            return;
        }
        assignments.add("updated_at = now()");
        jdbcTemplate.update("""
                UPDATE booking_roster_students
                SET %s
                WHERE id = ?
                """.formatted(String.join(", ", assignments)),
                rosterStudentId);
    }

    private void deleteStoredObject(UUID documentMetadataId) {
        DocumentMetadata metadata = documentMetadataRepository.findById(documentMetadataId).orElse(null);
        if (metadata == null) {
            return;
        }
        try {
            String bucket = metadata.getBucketName() != null ? metadata.getBucketName() : bucketName;
            s3Client.deleteObject(DeleteObjectRequest.builder()
                    .bucket(bucket)
                    .key(metadata.getObjectKey())
                    .build());
        } catch (RuntimeException exception) {
            log.warn("Unable to delete face enrollment S3 object for document {}: {}",
                    documentMetadataId, exception.getMessage());
        }
        documentMetadataRepository.delete(metadata);
    }

    private boolean tableExists(String table) {
        Boolean exists = jdbcTemplate.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM information_schema.tables
                    WHERE table_schema = 'public' AND table_name = ?
                )
                """, Boolean.class, table);
        return Boolean.TRUE.equals(exists);
    }

    private boolean columnExists(String table, String column) {
        Boolean exists = jdbcTemplate.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM information_schema.columns
                    WHERE table_schema = 'public' AND table_name = ? AND column_name = ?
                )
                """, Boolean.class, table, column);
        return Boolean.TRUE.equals(exists);
    }
}
