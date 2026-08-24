package com.ventourkids.features.media.service;

import com.ventourkids.features.identity.entity.DocumentMetadata;
import com.ventourkids.features.identity.repository.DocumentMetadataRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.core.sync.ResponseTransformer;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Collection;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class S3MediaStorageService implements MediaStorageService {
    private static final Logger log = LoggerFactory.getLogger(S3MediaStorageService.class);

    private final S3Client s3Client;
    private final S3Presigner s3Presigner;
    private final DocumentMetadataRepository documentMetadataRepository;
    private final String bucketName;

    public S3MediaStorageService(
            S3Client s3Client,
            S3Presigner s3Presigner,
            DocumentMetadataRepository documentMetadataRepository,
            @Value("${aws.s3.bucket:${aws.bucket-name:ventourkids-media}}") String bucketName) {
        this.s3Client = s3Client;
        this.s3Presigner = s3Presigner;
        this.documentMetadataRepository = documentMetadataRepository;
        this.bucketName = bucketName;
    }

    @Override
    public DocumentMetadata uploadTourMedia(byte[] bytes, String originalFilename, String contentType, UUID tourId) {
        String safeName = sanitizeFilename(originalFilename);
        String objectKey = "tour-media/" + tourId + "/" + UUID.randomUUID() + "-" + safeName;
        return upload(bytes, safeName, contentType, objectKey);
    }

    @Override
    public DocumentMetadata uploadTourPackageImage(
            byte[] bytes,
            String originalFilename,
            String contentType,
            UUID tourPackageId) {
        String safeName = sanitizeFilename(originalFilename);
        String objectKey = "tour-packages/" + tourPackageId + "/" + UUID.randomUUID() + "-" + safeName;
        return upload(bytes, safeName, contentType, objectKey);
    }

    private DocumentMetadata upload(byte[] bytes, String safeName, String contentType, String objectKey) {
        String mimeType = StringUtils.hasText(contentType) ? contentType : "application/octet-stream";

        PutObjectRequest putObjectRequest = PutObjectRequest.builder()
                .bucket(bucketName)
                .key(objectKey)
                .contentType(mimeType)
                .build();

        var putResult = s3Client.putObject(putObjectRequest, RequestBody.fromBytes(bytes));

        DocumentMetadata metadata = new DocumentMetadata();
        metadata.setBucketName(bucketName);
        metadata.setObjectKey(objectKey);
        metadata.setOriginalFilename(safeName);
        metadata.setMimeType(mimeType);
        metadata.setSizeBytes(bytes.length);
        metadata.setChecksumSha256(sha256(bytes));
        metadata.setEtag(putResult.eTag());
        metadata.setVisibility("PRIVATE");
        return documentMetadataRepository.save(metadata);
    }

    @Override
    public byte[] download(UUID documentMetadataId) {
        DocumentMetadata metadata = documentMetadataRepository.findById(documentMetadataId)
                .orElseThrow(() -> new IllegalArgumentException("Media file metadata not found"));
        if ("URL".equalsIgnoreCase(metadata.getStorageProvider())) {
            String url = metadata.getObjectKey();
            if (url == null || !url.startsWith("http")) {
                throw new IllegalArgumentException("URL-backed media has no fetchable URL");
            }
            try {
                java.net.http.HttpClient client = java.net.http.HttpClient.newBuilder()
                        .followRedirects(java.net.http.HttpClient.Redirect.NORMAL)
                        .connectTimeout(java.time.Duration.ofSeconds(15))
                        .build();
                java.net.http.HttpRequest request = java.net.http.HttpRequest.newBuilder()
                        .uri(java.net.URI.create(url))
                        .timeout(java.time.Duration.ofSeconds(60))
                        .GET()
                        .build();
                java.net.http.HttpResponse<byte[]> response = client.send(
                        request, java.net.http.HttpResponse.BodyHandlers.ofByteArray());
                if (response.statusCode() < 200 || response.statusCode() >= 300) {
                    throw new IllegalStateException("HTTP " + response.statusCode());
                }
                return response.body();
            } catch (Exception exception) {
                throw new IllegalStateException("Unable to download URL-backed media: " + exception.getMessage(),
                        exception);
            }
        }
        GetObjectRequest request = GetObjectRequest.builder()
                .bucket(metadata.getBucketName())
                .key(metadata.getObjectKey())
                .build();
        ResponseBytes<GetObjectResponse> response = s3Client.getObject(request, ResponseTransformer.toBytes());
        return response.asByteArray();
    }

    @Override
    public String generatePresignedGetUrl(UUID documentMetadataId) {
        DocumentMetadata metadata = documentMetadataRepository.findById(documentMetadataId)
                .orElseThrow(() -> new IllegalArgumentException("Media file metadata not found"));
        return generatePresignedGetUrl(metadata);
    }

    @Override
    public Map<UUID, String> generatePresignedGetUrls(Collection<UUID> documentMetadataIds) {
        Map<UUID, DocumentMetadata> metadataById = documentMetadataRepository.findAllById(documentMetadataIds)
                .stream()
                .collect(Collectors.toMap(DocumentMetadata::getId, Function.identity()));
        return documentMetadataIds.stream()
                .distinct()
                .collect(Collectors.toMap(
                        Function.identity(),
                        id -> {
                            DocumentMetadata metadata = metadataById.get(id);
                            if (metadata == null) {
                                throw new IllegalArgumentException("Media file metadata not found");
                            }
                            return generatePresignedGetUrl(metadata);
                        }));
    }

    private String generatePresignedGetUrl(DocumentMetadata metadata) {
        if ("URL".equalsIgnoreCase(metadata.getStorageProvider()) && metadata.getObjectKey().startsWith("http")) {
            return metadata.getObjectKey();
        }
        GetObjectPresignRequest request = GetObjectPresignRequest.builder()
                .signatureDuration(Duration.ofMinutes(15))
                .getObjectRequest(builder -> builder.bucket(metadata.getBucketName()).key(metadata.getObjectKey()))
                .build();
        return s3Presigner.presignGetObject(request).url().toString();
    }

    @Override
    public DocumentMetadata registerExistingObject(
            String objectKey,
            String originalFilename,
            String mimeType,
            long sizeBytes) {
        DocumentMetadata metadata = new DocumentMetadata();
        metadata.setBucketName(bucketName);
        metadata.setObjectKey(objectKey);
        metadata.setOriginalFilename(sanitizeFilename(originalFilename));
        metadata.setMimeType(StringUtils.hasText(mimeType) ? mimeType : "video/mp4");
        metadata.setSizeBytes(Math.max(sizeBytes, 0));
        metadata.setVisibility("PRIVATE");
        return documentMetadataRepository.save(metadata);
    }

    @Override
    public void delete(UUID documentMetadataId) {
        DocumentMetadata metadata = documentMetadataRepository.findById(documentMetadataId).orElse(null);
        if (metadata == null) {
            return;
        }
        if (!"URL".equalsIgnoreCase(metadata.getStorageProvider())) {
            try {
                s3Client.deleteObject(DeleteObjectRequest.builder()
                        .bucket(metadata.getBucketName())
                        .key(metadata.getObjectKey())
                        .build());
            } catch (RuntimeException exception) {
                log.warn("Unable to delete S3 object {}/{}: {}",
                        metadata.getBucketName(), metadata.getObjectKey(), exception.getMessage());
            }
        }
        documentMetadataRepository.delete(metadata);
    }

    private String sanitizeFilename(String originalFilename) {
        String fallback = "upload.bin";
        String filename = StringUtils.hasText(originalFilename) ? originalFilename : fallback;
        return filename.replaceAll("[^A-Za-z0-9._-]", "_");
    }

    private String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 algorithm is unavailable", exception);
        }
    }
}
