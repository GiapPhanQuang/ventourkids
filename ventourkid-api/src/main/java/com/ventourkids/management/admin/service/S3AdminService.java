package com.ventourkids.management.admin.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.service.AuditEventService;
import com.ventourkids.management.admin.dto.S3AdminListResponse;
import com.ventourkids.management.admin.dto.S3AdminObjectResponse;
import com.ventourkids.management.admin.dto.S3AdminPresignedUrlResponse;
import com.ventourkids.management.admin.dto.S3AdminUploadResponse;
import com.ventourkids.management.admin.dto.UpdateS3ObjectRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.CopyObjectRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.model.S3Object;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class S3AdminService {
    private static final int DEFAULT_MAX_KEYS = 50;
    private static final int MAX_KEYS_LIMIT = 200;
    private static final Duration DOWNLOAD_URL_TTL = Duration.ofMinutes(10);

    private final S3Client s3Client;
    private final S3Presigner s3Presigner;
    private final AuditEventService auditEventService;
    private final String bucketName;

    public S3AdminService(
            S3Client s3Client,
            S3Presigner s3Presigner,
            AuditEventService auditEventService,
            @Value("${aws.s3.bucket:${aws.bucket-name:ventourkids-media}}") String bucketName) {
        this.s3Client = s3Client;
        this.s3Presigner = s3Presigner;
        this.auditEventService = auditEventService;
        this.bucketName = bucketName;
    }

    public S3AdminListResponse listObjects(String prefix, String continuationToken, Integer maxKeys) {
        int resolvedMaxKeys = maxKeys == null ? DEFAULT_MAX_KEYS : Math.min(Math.max(maxKeys, 1), MAX_KEYS_LIMIT);
        String normalizedPrefix = normalizePrefix(prefix, false);

        try {
            ListObjectsV2Request request = ListObjectsV2Request.builder()
                    .bucket(bucketName)
                    .prefix(normalizedPrefix)
                    .continuationToken(StringUtils.hasText(continuationToken) ? continuationToken : null)
                    .maxKeys(resolvedMaxKeys)
                    .build();

            var response = s3Client.listObjectsV2(request);
            List<S3AdminObjectResponse> objects = response.contents().stream()
                    .map(this::toObjectResponse)
                    .toList();
            return new S3AdminListResponse(
                    bucketName,
                    normalizedPrefix,
                    resolvedMaxKeys,
                    response.isTruncated(),
                    response.nextContinuationToken(),
                    objects);
        } catch (SdkException exception) {
            throw s3Failure("S3_LIST_FAILED", "Cannot list S3 objects", exception);
        }
    }

    public S3AdminPresignedUrlResponse generateDownloadUrl(String key) {
        String normalizedKey = normalizeKey(key);
        Instant expiresAt = Instant.now().plus(DOWNLOAD_URL_TTL);
        try {
            GetObjectPresignRequest request = GetObjectPresignRequest.builder()
                    .signatureDuration(DOWNLOAD_URL_TTL)
                    .getObjectRequest(builder -> builder.bucket(bucketName).key(normalizedKey))
                    .build();
            String url = s3Presigner.presignGetObject(request).url().toString();
            return new S3AdminPresignedUrlResponse(normalizedKey, url, expiresAt);
        } catch (SdkException exception) {
            throw s3Failure("S3_PRESIGN_FAILED", "Cannot create S3 download URL", exception);
        }
    }

    public S3AdminUploadResponse uploadObject(UUID actorId, MultipartFile file, String prefix) {
        if (file == null || file.isEmpty()) {
            throw new AppException("S3_FILE_REQUIRED", "Upload file is required", HttpStatus.BAD_REQUEST);
        }

        String safeName = sanitizeFilename(file.getOriginalFilename());
        String key = normalizePrefix(prefix, true) + UUID.randomUUID() + "-" + safeName;
        String contentType = StringUtils.hasText(file.getContentType()) ? file.getContentType() : "application/octet-stream";

        try {
            PutObjectRequest request = PutObjectRequest.builder()
                    .bucket(bucketName)
                    .key(key)
                    .contentType(contentType)
                    .build();
            var result = s3Client.putObject(request, RequestBody.fromInputStream(file.getInputStream(), file.getSize()));
            auditEventService.write(actorId, actorId, "S3_OBJECT_UPLOADED", key);
            return new S3AdminUploadResponse(bucketName, key, safeName, file.getSize(), result.eTag());
        } catch (IOException exception) {
            throw new AppException("S3_UPLOAD_READ_FAILED", "Cannot read uploaded file", HttpStatus.BAD_REQUEST);
        } catch (SdkException exception) {
            throw s3Failure("S3_UPLOAD_FAILED", "Cannot upload S3 object", exception);
        }
    }

    public List<S3AdminUploadResponse> uploadObjects(UUID actorId, List<MultipartFile> files, String prefix) {
        if (files == null || files.isEmpty()) {
            throw new AppException("S3_FILES_REQUIRED", "At least one upload file is required", HttpStatus.BAD_REQUEST);
        }
        if (files.size() > 20) {
            throw new AppException("S3_BATCH_TOO_LARGE", "Batch upload supports at most 20 files", HttpStatus.BAD_REQUEST);
        }
        return files.stream()
                .map(file -> uploadObject(actorId, file, prefix))
                .toList();
    }

    public S3AdminObjectResponse updateObject(UUID actorId, String key, UpdateS3ObjectRequest request) {
        String sourceKey = normalizeKey(key);
        String destinationKey = normalizeKey(request.newKey());
        if (sourceKey.equals(destinationKey)) {
            throw new AppException("S3_KEY_UNCHANGED", "New S3 object key must be different", HttpStatus.BAD_REQUEST);
        }

        boolean overwrite = Boolean.TRUE.equals(request.overwrite());
        try {
            ensureObjectExists(sourceKey, "S3_SOURCE_NOT_FOUND", "Source S3 object does not exist");
            if (!overwrite && objectExists(destinationKey)) {
                throw new AppException("S3_TARGET_EXISTS", "Target S3 object already exists", HttpStatus.CONFLICT);
            }

            s3Client.copyObject(CopyObjectRequest.builder()
                    .sourceBucket(bucketName)
                    .sourceKey(sourceKey)
                    .destinationBucket(bucketName)
                    .destinationKey(destinationKey)
                    .build());
            s3Client.deleteObject(DeleteObjectRequest.builder()
                    .bucket(bucketName)
                    .key(sourceKey)
                    .build());
            auditEventService.write(actorId, actorId, "S3_OBJECT_RENAMED",
                    sourceKey + " -> " + destinationKey + auditReason(request.reason()));
            return describeObject(destinationKey);
        } catch (AppException exception) {
            throw exception;
        } catch (SdkException exception) {
            throw s3Failure("S3_UPDATE_FAILED", "Cannot update S3 object", exception);
        }
    }

    public void deleteObject(UUID actorId, String key) {
        String normalizedKey = normalizeKey(key);
        try {
            s3Client.deleteObject(DeleteObjectRequest.builder()
                    .bucket(bucketName)
                    .key(normalizedKey)
                    .build());
            auditEventService.write(actorId, actorId, "S3_OBJECT_DELETED", normalizedKey);
        } catch (SdkException exception) {
            throw s3Failure("S3_DELETE_FAILED", "Cannot delete S3 object", exception);
        }
    }

    private S3AdminObjectResponse toObjectResponse(S3Object object) {
        return new S3AdminObjectResponse(
                object.key(),
                object.key().substring(object.key().lastIndexOf('/') + 1),
                object.size(),
                object.eTag(),
                object.storageClassAsString(),
                object.lastModified());
    }

    private S3AdminObjectResponse describeObject(String key) {
        HeadObjectResponse object = s3Client.headObject(HeadObjectRequest.builder()
                .bucket(bucketName)
                .key(key)
                .build());
        return new S3AdminObjectResponse(
                key,
                key.substring(key.lastIndexOf('/') + 1),
                object.contentLength(),
                object.eTag(),
                object.storageClassAsString(),
                object.lastModified());
    }

    private void ensureObjectExists(String key, String code, String message) {
        if (!objectExists(key)) {
            throw new AppException(code, message, HttpStatus.NOT_FOUND);
        }
    }

    private boolean objectExists(String key) {
        try {
            s3Client.headObject(HeadObjectRequest.builder()
                    .bucket(bucketName)
                    .key(key)
                    .build());
            return true;
        } catch (S3Exception exception) {
            if (exception.statusCode() == HttpStatus.NOT_FOUND.value()) {
                return false;
            }
            throw exception;
        }
    }

    private String normalizePrefix(String prefix, boolean ensureTrailingSlash) {
        if (!StringUtils.hasText(prefix)) {
            return "";
        }
        String normalized = prefix.trim().replace('\\', '/');
        while (normalized.startsWith("/")) {
            normalized = normalized.substring(1);
        }
        if (StringUtils.hasText(normalized) && ensureTrailingSlash && !normalized.endsWith("/")) {
            normalized += "/";
        }
        return normalized;
    }

    private String normalizeKey(String key) {
        String normalized = normalizePrefix(key, false);
        if (!StringUtils.hasText(normalized)) {
            throw new AppException("S3_KEY_REQUIRED", "S3 object key is required", HttpStatus.BAD_REQUEST);
        }
        return normalized;
    }

    private String sanitizeFilename(String originalFilename) {
        String filename = StringUtils.hasText(originalFilename) ? originalFilename : "upload.bin";
        return filename.replaceAll("[^A-Za-z0-9._-]", "_");
    }

    private String auditReason(String reason) {
        return StringUtils.hasText(reason) ? " (" + reason.trim() + ")" : "";
    }

    private AppException s3Failure(String code, String message, SdkException exception) {
        String details = exception instanceof S3Exception s3Exception && s3Exception.awsErrorDetails() != null
                ? s3Exception.awsErrorDetails().errorMessage()
                : exception.getMessage();
        return new AppException(code, message + ": " + details, HttpStatus.BAD_GATEWAY);
    }
}
