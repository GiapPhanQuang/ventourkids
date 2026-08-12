package com.ventourkids.features.aiassistant.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.aiassistant.dto.AiKnowledgeDocumentResponse;
import com.ventourkids.features.aiassistant.entity.AiKnowledgeChunk;
import com.ventourkids.features.aiassistant.repository.AiKnowledgeChunkRepository;
import com.ventourkids.features.identity.entity.DocumentMetadata;
import com.ventourkids.features.identity.repository.DocumentMetadataRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class AiKnowledgeDocumentService {
    private final S3Client s3Client;
    private final DocumentMetadataRepository documentMetadataRepository;
    private final AiKnowledgeChunkRepository knowledgeChunkRepository;
    private final String bucketName;

    public AiKnowledgeDocumentService(
            S3Client s3Client,
            DocumentMetadataRepository documentMetadataRepository,
            AiKnowledgeChunkRepository knowledgeChunkRepository,
            @Value("${aws.s3.bucket:${aws.bucket-name:ventourkids-media}}") String bucketName) {
        this.s3Client = s3Client;
        this.documentMetadataRepository = documentMetadataRepository;
        this.knowledgeChunkRepository = knowledgeChunkRepository;
        this.bucketName = bucketName;
    }

    @Transactional(readOnly = true)
    public List<AiKnowledgeDocumentResponse> listAll() {
        Map<UUID, AiKnowledgeChunk> latestChunkByDocument = new LinkedHashMap<>();
        for (AiKnowledgeChunk chunk : knowledgeChunkRepository.findByDocumentMetadataIsNotNullOrderByUpdatedAtDesc()) {
            latestChunkByDocument.putIfAbsent(chunk.getDocumentMetadata().getId(), chunk);
        }
        return latestChunkByDocument.values().stream()
                .map(this::toResponseFromChunk)
                .toList();
    }

    @Transactional
    public DocumentMetadata createMarkdownDocument(
            byte[] bytes,
            String originalFilename,
            String contentType,
            String sourceRef,
            UUID actorId) {
        if (bytes == null || bytes.length == 0) {
            throw new AppException("AI_KB_UPLOAD_INVALID", "Knowledge file is required", HttpStatus.BAD_REQUEST);
        }

        String normalizedSourceRef = AiKnowledgeChunkService.normalizeSourceRef(sourceRef);

        String safeName = sanitizeFilename(originalFilename);
        String mimeType = StringUtils.hasText(contentType) ? contentType.toLowerCase(Locale.ROOT) : "text/markdown";
        String objectKey = "ai-knowledge/" + normalizedSourceRef + "/" + UUID.randomUUID() + "-" + safeName;

        PutObjectRequest request = PutObjectRequest.builder()
                .bucket(bucketName)
                .key(objectKey)
                .contentType(mimeType)
                .build();

        var putResult = s3Client.putObject(request, RequestBody.fromBytes(bytes));
        try {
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
        } catch (RuntimeException exception) {
            s3Client.deleteObject(DeleteObjectRequest.builder().bucket(bucketName).key(objectKey).build());
            throw exception;
        }
    }

    private AiKnowledgeDocumentResponse toResponseFromChunk(AiKnowledgeChunk chunk) {
        DocumentMetadata document = chunk.getDocumentMetadata();
        return new AiKnowledgeDocumentResponse(
                document.getId(),
                document.getId(),
                chunk.getSourceRef(),
                document.getOriginalFilename(),
                document.getObjectKey(),
                true,
                chunk.getUpdatedBy(),
                chunk.getUpdatedAt()
        );
    }

    private String sanitizeFilename(String originalFilename) {
        String fallback = "knowledge.md";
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
