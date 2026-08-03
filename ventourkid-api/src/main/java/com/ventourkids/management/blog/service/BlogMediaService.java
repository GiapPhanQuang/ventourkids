package com.ventourkids.management.blog.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.entity.DocumentMetadata;
import com.ventourkids.features.identity.repository.DocumentMetadataRepository;
import com.ventourkids.management.blog.dto.BlogMediaAssetJson;
import com.ventourkids.management.blog.dto.BlogMediaUploadResponse;
import com.ventourkids.management.blog.entity.BlogMediaType;
import com.ventourkids.management.blog.entity.BlogMediaUsage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class BlogMediaService {
    private static final long IMAGE_MAX_BYTES = 10L * 1024 * 1024;
    private static final long VIDEO_MAX_BYTES = 50L * 1024 * 1024;
    private static final Set<String> IMAGE_MIME_TYPES = Set.of(
            "image/jpeg", "image/png", "image/webp", "image/gif");
    private static final Set<String> VIDEO_MIME_TYPES = Set.of(
            "video/mp4", "video/webm");

    private final S3Client s3Client;
    private final S3Presigner s3Presigner;
    private final DocumentMetadataRepository documentMetadataRepository;
    private final BlogMediaLibraryStore blogMediaLibraryStore;
    private final String bucketName;

    public BlogMediaService(
            S3Client s3Client,
            S3Presigner s3Presigner,
            DocumentMetadataRepository documentMetadataRepository,
            BlogMediaLibraryStore blogMediaLibraryStore,
            @Value("${aws.s3.bucket:${aws.bucket-name:ventourkids-media}}") String bucketName) {
        this.s3Client = s3Client;
        this.s3Presigner = s3Presigner;
        this.documentMetadataRepository = documentMetadataRepository;
        this.blogMediaLibraryStore = blogMediaLibraryStore;
        this.bucketName = bucketName;
    }

    @Transactional
    public BlogMediaUploadResponse upload(MultipartFile file, BlogMediaUsage usage, UUID actorId) {
        byte[] bytes = readAndValidate(file);
        String mimeType = file.getContentType().toLowerCase(Locale.ROOT);
        BlogMediaType mediaType = IMAGE_MIME_TYPES.contains(mimeType)
                ? BlogMediaType.IMAGE
                : BlogMediaType.VIDEO;
        if (usage == BlogMediaUsage.COVER && mediaType != BlogMediaType.IMAGE) {
            throw new AppException("BLOG_MEDIA_COVER_IMAGE_REQUIRED",
                    "Cover media must be an image", HttpStatus.BAD_REQUEST);
        }

        String safeName = sanitizeFilename(file.getOriginalFilename());
        String objectKey = "blog-media/" + actorId + "/" + UUID.randomUUID() + "-" + safeName;
        PutObjectRequest request = PutObjectRequest.builder()
                .bucket(bucketName)
                .key(objectKey)
                .contentType(mimeType)
                .cacheControl("public, max-age=31536000, immutable")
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
            metadata.setVisibility("PUBLIC");
            metadata = documentMetadataRepository.save(metadata);

            UUID assetId = UUID.randomUUID();
            BlogMediaAssetJson asset = new BlogMediaAssetJson(
                    assetId,
                    metadata.getId(),
                    actorId,
                    mediaType,
                    usage,
                    Instant.now());
            blogMediaLibraryStore.append(asset, actorId);

            return new BlogMediaUploadResponse(
                    assetId,
                    "/api/v1/public/blog-media/" + assetId,
                    metadata.getOriginalFilename(),
                    metadata.getMimeType(),
                    metadata.getSizeBytes(),
                    mediaType,
                    usage);
        } catch (RuntimeException exception) {
            s3Client.deleteObject(DeleteObjectRequest.builder().bucket(bucketName).key(objectKey).build());
            throw exception;
        }
    }

    @Transactional
    public List<BlogMediaUploadResponse> uploadBatch(List<MultipartFile> files, BlogMediaUsage usage, UUID actorId) {
        validateBatch(files);
        return files.stream()
                .map(file -> upload(file, usage, actorId))
                .toList();
    }

    @Transactional(readOnly = true)
    public String generatePublicUrl(UUID assetId) {
        BlogMediaAssetJson asset = blogMediaLibraryStore.findById(assetId)
                .orElseThrow(() -> new AppException("BLOG_MEDIA_NOT_FOUND",
                        "Blog media not found", HttpStatus.NOT_FOUND));
        DocumentMetadata metadata = documentMetadataRepository.findById(asset.documentMetadataId())
                .orElseThrow(() -> new AppException("BLOG_MEDIA_NOT_FOUND",
                        "Blog media not found", HttpStatus.NOT_FOUND));
        GetObjectPresignRequest request = GetObjectPresignRequest.builder()
                .signatureDuration(Duration.ofHours(1))
                .getObjectRequest(builder -> builder
                        .bucket(metadata.getBucketName())
                        .key(metadata.getObjectKey())
                        .responseContentType(metadata.getMimeType()))
                .build();
        return s3Presigner.presignGetObject(request).url().toString();
    }

    private byte[] readAndValidate(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new AppException("BLOG_MEDIA_REQUIRED", "Media file is required", HttpStatus.BAD_REQUEST);
        }
        String mimeType = StringUtils.hasText(file.getContentType())
                ? file.getContentType().toLowerCase(Locale.ROOT)
                : "";
        BlogMediaType type;
        long maxBytes;
        if (IMAGE_MIME_TYPES.contains(mimeType)) {
            type = BlogMediaType.IMAGE;
            maxBytes = IMAGE_MAX_BYTES;
        } else if (VIDEO_MIME_TYPES.contains(mimeType)) {
            type = BlogMediaType.VIDEO;
            maxBytes = VIDEO_MAX_BYTES;
        } else {
            throw new AppException("BLOG_MEDIA_TYPE_NOT_ALLOWED",
                    "Only JPEG, PNG, WebP, GIF, MP4 and WebM are allowed", HttpStatus.BAD_REQUEST);
        }
        if (file.getSize() > maxBytes) {
            throw new AppException("BLOG_MEDIA_TOO_LARGE",
                    type == BlogMediaType.IMAGE
                            ? "Image size must not exceed 10 MB"
                            : "Video size must not exceed 50 MB",
                    HttpStatus.PAYLOAD_TOO_LARGE);
        }
        try {
            byte[] bytes = file.getBytes();
            if (!matchesSignature(bytes, mimeType)) {
                throw new AppException("BLOG_MEDIA_SIGNATURE_INVALID",
                        "File content does not match its declared media type", HttpStatus.BAD_REQUEST);
            }
            return bytes;
        } catch (IOException exception) {
            throw new AppException("BLOG_MEDIA_READ_FAILED",
                    "Unable to read media file", HttpStatus.BAD_REQUEST);
        }
    }

    private void validateBatch(List<MultipartFile> files) {
        if (files == null || files.isEmpty()) {
            throw new AppException("BLOG_MEDIA_BATCH_REQUIRED",
                    "At least one media file is required", HttpStatus.BAD_REQUEST);
        }
        if (files.size() > 20) {
            throw new AppException("BLOG_MEDIA_BATCH_TOO_LARGE",
                    "Batch upload supports at most 20 media files", HttpStatus.BAD_REQUEST);
        }
    }

    private boolean matchesSignature(byte[] bytes, String mimeType) {
        return switch (mimeType) {
            case "image/jpeg" -> startsWith(bytes, 0xFF, 0xD8, 0xFF);
            case "image/png" -> startsWith(bytes, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A);
            case "image/gif" -> startsWith(bytes, 0x47, 0x49, 0x46, 0x38);
            case "image/webp" -> startsWith(bytes, 0x52, 0x49, 0x46, 0x46)
                    && hasAt(bytes, 8, 0x57, 0x45, 0x42, 0x50);
            case "video/mp4" -> hasAt(bytes, 4, 0x66, 0x74, 0x79, 0x70);
            case "video/webm" -> startsWith(bytes, 0x1A, 0x45, 0xDF, 0xA3);
            default -> false;
        };
    }

    private boolean startsWith(byte[] bytes, int... signature) {
        return hasAt(bytes, 0, signature);
    }

    private boolean hasAt(byte[] bytes, int offset, int... signature) {
        if (bytes.length < offset + signature.length) {
            return false;
        }
        for (int i = 0; i < signature.length; i++) {
            if ((bytes[offset + i] & 0xFF) != signature[i]) {
                return false;
            }
        }
        return true;
    }

    private String sanitizeFilename(String originalFilename) {
        String filename = StringUtils.hasText(originalFilename) ? originalFilename : "upload.bin";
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
