package com.ventourkids.management.blog.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.entity.DocumentMetadata;
import com.ventourkids.features.identity.repository.DocumentMetadataRepository;
import com.ventourkids.management.blog.dto.BlogMediaAssetJson;
import com.ventourkids.management.blog.entity.BlogMediaType;
import com.ventourkids.management.blog.entity.BlogMediaUsage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectResponse;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BlogMediaServiceTest {
    @Mock
    private S3Client s3Client;
    @Mock
    private S3Presigner s3Presigner;
    @Mock
    private DocumentMetadataRepository documentMetadataRepository;
    @Mock
    private BlogMediaLibraryStore blogMediaLibraryStore;

    private BlogMediaService service;

    @BeforeEach
    void setUp() {
        service = new BlogMediaService(
                s3Client,
                s3Presigner,
                documentMetadataRepository,
                blogMediaLibraryStore,
                "ventourkids-media-test");
    }

    @Test
    void uploadRejectsEmptyFile() {
        MockMultipartFile file = new MockMultipartFile("file", "cover.png", "image/png", new byte[0]);

        AppException error = assertThrows(AppException.class,
                () -> service.upload(file, BlogMediaUsage.COVER, UUID.randomUUID()));

        assertEquals("BLOG_MEDIA_REQUIRED", error.getCode());
    }

    @Test
    void uploadRejectsUnsupportedMimeType() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "notes.txt", "text/plain", "hello".getBytes());

        AppException error = assertThrows(AppException.class,
                () -> service.upload(file, BlogMediaUsage.CONTENT, UUID.randomUUID()));

        assertEquals("BLOG_MEDIA_TYPE_NOT_ALLOWED", error.getCode());
    }

    @Test
    void coverUploadRejectsVideo() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "clip.mp4", "video/mp4", minimalMp4Bytes());

        AppException error = assertThrows(AppException.class,
                () -> service.upload(file, BlogMediaUsage.COVER, UUID.randomUUID()));

        assertEquals("BLOG_MEDIA_COVER_IMAGE_REQUIRED", error.getCode());
    }

    @Test
    void uploadRejectsOversizedImage() {
        byte[] bytes = new byte[10 * 1024 * 1024 + 1];
        bytes[0] = (byte) 0x89;
        bytes[1] = 0x50;
        bytes[2] = 0x4E;
        bytes[3] = 0x47;
        bytes[4] = 0x0D;
        bytes[5] = 0x0A;
        bytes[6] = 0x1A;
        bytes[7] = 0x0A;
        MockMultipartFile file = new MockMultipartFile("file", "cover.png", "image/png", bytes);

        AppException error = assertThrows(AppException.class,
                () -> service.upload(file, BlogMediaUsage.COVER, UUID.randomUUID()));

        assertEquals("BLOG_MEDIA_TOO_LARGE", error.getCode());
    }

    @Test
    void uploadRejectsFileSignatureMismatch() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "cover.png", "image/png", "not-a-png".getBytes());

        AppException error = assertThrows(AppException.class,
                () -> service.upload(file, BlogMediaUsage.CONTENT, UUID.randomUUID()));

        assertEquals("BLOG_MEDIA_SIGNATURE_INVALID", error.getCode());
    }

    @Test
    void uploadStoresImageOnS3AndReturnsStableAssetUrl() {
        UUID actorId = UUID.randomUUID();
        UUID metadataId = UUID.randomUUID();
        MockMultipartFile file = new MockMultipartFile(
                "file", "cover.png", "image/png", minimalPngBytes());

        when(s3Client.putObject(any(PutObjectRequest.class), any(RequestBody.class)))
                .thenReturn(PutObjectResponse.builder().eTag("etag-1").build());
        when(documentMetadataRepository.save(any(DocumentMetadata.class))).thenAnswer(invocation -> {
            DocumentMetadata metadata = invocation.getArgument(0);
            metadata.setId(metadataId);
            return metadata;
        });
        when(blogMediaLibraryStore.append(any(BlogMediaAssetJson.class), eq(actorId)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.upload(file, BlogMediaUsage.COVER, actorId);

        assertEquals("/api/v1/public/blog-media/" + response.id(), response.url());
        assertEquals(BlogMediaType.IMAGE, response.mediaType());
        assertEquals(BlogMediaUsage.COVER, response.usage());

        ArgumentCaptor<PutObjectRequest> putCaptor = ArgumentCaptor.forClass(PutObjectRequest.class);
        verify(s3Client).putObject(putCaptor.capture(), any(RequestBody.class));
        assertTrue(putCaptor.getValue().key().startsWith("blog-media/" + actorId + "/"));

        ArgumentCaptor<BlogMediaAssetJson> assetCaptor = ArgumentCaptor.forClass(BlogMediaAssetJson.class);
        verify(blogMediaLibraryStore).append(assetCaptor.capture(), eq(actorId));
        assertEquals(metadataId, assetCaptor.getValue().documentMetadataId());
        assertEquals(actorId, assetCaptor.getValue().uploadedBy());
        assertEquals(response.id(), assetCaptor.getValue().id());
    }

    @Test
    void uploadDeletesS3ObjectWhenPersistenceFails() {
        UUID actorId = UUID.randomUUID();
        MockMultipartFile file = new MockMultipartFile(
                "file", "cover.png", "image/png", minimalPngBytes());
        when(s3Client.putObject(any(PutObjectRequest.class), any(RequestBody.class)))
                .thenReturn(PutObjectResponse.builder().eTag("etag-1").build());
        when(documentMetadataRepository.save(any(DocumentMetadata.class)))
                .thenThrow(new RuntimeException("db down"));

        assertThrows(RuntimeException.class, () -> service.upload(file, BlogMediaUsage.COVER, actorId));

        verify(s3Client).deleteObject(any(DeleteObjectRequest.class));
    }

    @Test
    void generatePublicUrlRequiresExistingAsset() {
        UUID assetId = UUID.randomUUID();
        when(blogMediaLibraryStore.findById(assetId)).thenReturn(Optional.empty());

        AppException error = assertThrows(AppException.class, () -> service.generatePublicUrl(assetId));

        assertEquals("BLOG_MEDIA_NOT_FOUND", error.getCode());
    }

    @Test
    void generatePublicUrlRequiresDocumentMetadata() {
        UUID assetId = UUID.randomUUID();
        UUID metadataId = UUID.randomUUID();
        when(blogMediaLibraryStore.findById(assetId)).thenReturn(Optional.of(new BlogMediaAssetJson(
                assetId,
                metadataId,
                UUID.randomUUID(),
                BlogMediaType.IMAGE,
                BlogMediaUsage.CONTENT,
                Instant.now())));
        when(documentMetadataRepository.findById(metadataId)).thenReturn(Optional.empty());

        AppException error = assertThrows(AppException.class, () -> service.generatePublicUrl(assetId));

        assertEquals("BLOG_MEDIA_NOT_FOUND", error.getCode());
    }

    private byte[] minimalPngBytes() {
        return new byte[] {
                (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
                0x00, 0x00, 0x00, 0x0D
        };
    }

    private byte[] minimalMp4Bytes() {
        byte[] bytes = new byte[12];
        bytes[4] = 0x66;
        bytes[5] = 0x74;
        bytes[6] = 0x79;
        bytes[7] = 0x70;
        return bytes;
    }
}
