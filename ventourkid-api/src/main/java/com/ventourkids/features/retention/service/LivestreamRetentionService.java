package com.ventourkids.features.retention.service;

import com.ventourkids.features.livestream.entity.LivestreamSession;
import com.ventourkids.features.livestream.repository.LivestreamSessionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Hard-deletes livestream recording objects past retention
 * (COMPLETED plan window and/or recordingRetentionExpiresAt).
 */
@Service
public class LivestreamRetentionService {

    private static final Logger log = LoggerFactory.getLogger(LivestreamRetentionService.class);

    private final RetentionLegalHoldService legalHoldService;
    private final LivestreamSessionRepository sessionRepository;
    private final S3Client s3Client;
    private final String bucketName;

    public LivestreamRetentionService(
            RetentionLegalHoldService legalHoldService,
            LivestreamSessionRepository sessionRepository,
            S3Client s3Client,
            @Value("${aws.s3.bucket:${aws.bucket-name:ventourkids-local}}") String bucketName) {
        this.legalHoldService = legalHoldService;
        this.sessionRepository = sessionRepository;
        this.s3Client = s3Client;
        this.bucketName = bucketName;
    }

    @Transactional
    public int purgeByOperationPlan(UUID planId) {
        if (legalHoldService.hasOpenIncident(planId)) {
            log.info("Skipping livestream purge for plan {} due to OPEN incident legal hold", planId);
            return 0;
        }

        List<LivestreamSession> sessions = sessionRepository.findAllByTourIdWithRecording(planId);
        int deleted = 0;
        for (LivestreamSession session : sessions) {
            if (purgeRecording(session)) {
                deleted++;
            }
        }
        if (deleted > 0) {
            log.info("Livestream retention purged {} recordings for plan {}", deleted, planId);
        }
        return deleted;
    }

    /** Global sweep for sessions whose recordingRetentionExpiresAt elapsed (any tour). */
    @Transactional
    public int purgeGloballyExpired(Instant now) {
        List<LivestreamSession> expired = sessionRepository.findExpiredRecordings(now);
        int deleted = 0;
        for (LivestreamSession session : expired) {
            if (purgeRecording(session)) {
                deleted++;
            }
        }
        return deleted;
    }

    private boolean purgeRecording(LivestreamSession session) {
        if (!StringUtils.hasText(session.getS3Url())) {
            return false;
        }
        deleteS3Url(session.getS3Url());
        session.setS3Url(null);
        sessionRepository.save(session);
        return true;
    }

    private void deleteS3Url(String s3Url) {
        try {
            String key = null;
            String bucket = bucketName;
            if (s3Url.startsWith("s3://")) {
                URI uri = URI.create(s3Url);
                bucket = uri.getHost();
                key = uri.getPath() != null && uri.getPath().startsWith("/")
                        ? uri.getPath().substring(1)
                        : uri.getPath();
            } else if (s3Url.contains(".amazonaws.com/")) {
                key = s3Url.substring(s3Url.indexOf(".amazonaws.com/") + ".amazonaws.com/".length());
            } else if (s3Url.startsWith("http")) {
                URI uri = URI.create(s3Url);
                key = uri.getPath() != null && uri.getPath().startsWith("/")
                        ? uri.getPath().substring(1)
                        : uri.getPath();
            } else {
                key = s3Url;
            }
            if (!StringUtils.hasText(key)) {
                return;
            }
            s3Client.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(key).build());
        } catch (RuntimeException exception) {
            log.warn("Unable to delete livestream recording {}: {}", s3Url, exception.getMessage());
        }
    }
}
