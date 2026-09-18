package com.ventourkids.features.retention.service;

import com.ventourkids.features.identity.entity.DocumentMetadata;
import com.ventourkids.features.identity.repository.DocumentMetadataRepository;
import com.ventourkids.features.identity.service.AuditEventService;
import com.ventourkids.features.retention.repository.RetentionJdbcRepository;
import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.integration.kafka.KafkaEventPublisher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class FaceRetentionService {

    private static final Logger log = LoggerFactory.getLogger(FaceRetentionService.class);

    private final BookingRosterStudentRepository rosterStudentRepository;
    private final DocumentMetadataRepository documentMetadataRepository;
    private final RetentionLegalHoldService legalHoldService;
    private final AuditEventService auditEventService;
    private final KafkaEventPublisher kafkaEventPublisher;
    private final RetentionJdbcRepository retentionRepository;
    private final S3Client s3Client;
    private final String bucketName;

    public FaceRetentionService(
            BookingRosterStudentRepository rosterStudentRepository,
            DocumentMetadataRepository documentMetadataRepository,
            RetentionLegalHoldService legalHoldService,
            AuditEventService auditEventService,
            KafkaEventPublisher kafkaEventPublisher,
            RetentionJdbcRepository retentionRepository,
            S3Client s3Client,
            @Value("${aws.s3.bucket:${aws.bucket-name:ventourkids-local}}") String bucketName) {
        this.rosterStudentRepository = rosterStudentRepository;
        this.documentMetadataRepository = documentMetadataRepository;
        this.legalHoldService = legalHoldService;
        this.auditEventService = auditEventService;
        this.kafkaEventPublisher = kafkaEventPublisher;
        this.retentionRepository = retentionRepository;
        this.s3Client = s3Client;
        this.bucketName = bucketName;
    }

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
        Set<UUID> documentIds = new LinkedHashSet<>(retentionRepository.findCaptureDocumentIds(rosterStudentId));
        UUID profileImageId = retentionRepository.findProfileImageDocumentMetadataId(rosterStudentId);
        if (profileImageId != null) documentIds.add(profileImageId);

        int embeddingsDeleted = retentionRepository.deleteEmbeddings(rosterStudentId);
        retentionRepository.deleteEnrollmentCaptures(rosterStudentId);
        retentionRepository.clearRosterProfileImage(rosterStudentId, "profile_image_document_metadata_id = NULL");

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
        kafkaEventPublisher.publishElasticsearchSyncEvent("CONSENT_FACE_REVOKED", esPayload);
        return true;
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
}
