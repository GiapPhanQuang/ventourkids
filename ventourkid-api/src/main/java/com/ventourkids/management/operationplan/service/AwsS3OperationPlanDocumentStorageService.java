package com.ventourkids.management.operationplan.service;

import com.ventourkids.features.identity.entity.DocumentMetadata;
import com.ventourkids.features.identity.repository.DocumentMetadataRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;

import java.io.IOException;
import java.time.Duration;
import java.util.UUID;

/**
 * Mirrors AwsS3ContractStorageService/AwsS3ProofDocumentStorageService with an
 * operation-plan-insurances/ key prefix. Reuses the shared DocumentMetadata entity.
 */
@Service
public class AwsS3OperationPlanDocumentStorageService implements OperationPlanDocumentStorageService {

    private final S3Client s3Client;
    private final S3Presigner s3Presigner;
    private final DocumentMetadataRepository documentMetadataRepository;
    private final String bucketName;

    public AwsS3OperationPlanDocumentStorageService(S3Client s3Client,
            S3Presigner s3Presigner,
            DocumentMetadataRepository documentMetadataRepository,
            @Value("${aws.s3.bucket:ventourkids-330201062977-ap-southeast-1-an}") String bucketName) {
        this.s3Client = s3Client;
        this.s3Presigner = s3Presigner;
        this.documentMetadataRepository = documentMetadataRepository;
        this.bucketName = bucketName;
    }

    @Override
    public DocumentMetadata uploadDocument(MultipartFile file) {
        String objectKey = "operation-plan-insurances/" + UUID.randomUUID() + "-" + file.getOriginalFilename();

        try {
            PutObjectRequest putObjectRequest = PutObjectRequest.builder()
                    .bucket(bucketName)
                    .key(objectKey)
                    .contentType(file.getContentType())
                    .build();

            s3Client.putObject(putObjectRequest, RequestBody.fromInputStream(file.getInputStream(), file.getSize()));

            DocumentMetadata metadata = new DocumentMetadata();
            metadata.setBucketName(bucketName);
            metadata.setObjectKey(objectKey);
            metadata.setOriginalFilename(file.getOriginalFilename());
            metadata.setMimeType(file.getContentType() != null ? file.getContentType() : "application/octet-stream");
            metadata.setSizeBytes(file.getSize());

            return documentMetadataRepository.save(metadata);
        } catch (IOException e) {
            throw new RuntimeException("Failed to upload operation plan document", e);
        }
    }

    @Override
    public String generatePresignedGetUrl(UUID documentId) {
        if (documentId == null) {
            throw new IllegalArgumentException("Document id must not be null");
        }
        DocumentMetadata metadata = documentMetadataRepository.findById(documentId)
                .orElseThrow(() -> new IllegalArgumentException("Document not found"));

        GetObjectPresignRequest presignRequest = GetObjectPresignRequest.builder()
                .signatureDuration(Duration.ofMinutes(15))
                .getObjectRequest(req -> req.bucket(metadata.getBucketName()).key(metadata.getObjectKey()))
                .build();

        PresignedGetObjectRequest presignedRequest = s3Presigner.presignGetObject(presignRequest);
        return presignedRequest.url().toString();
    }
}
