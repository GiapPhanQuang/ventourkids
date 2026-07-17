package com.ventourkids.management.blog.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.entity.DocumentMetadata;
import com.ventourkids.features.identity.repository.DocumentMetadataRepository;
import com.ventourkids.management.blog.entity.BlogMediaAsset;
import com.ventourkids.management.blog.entity.BlogMediaType;
import com.ventourkids.management.blog.entity.BlogMediaUsage;
import com.ventourkids.management.blog.repository.BlogMediaAssetRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectResponse;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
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
    private BlogMediaAssetRepository blogMediaAssetRepository;

    private BlogMediaService service;

    @BeforeEach
    void setUp() {
        service = new BlogMediaService(
                s3Client,
                s3Presigner,
                documentMetadataRepository,
                blogMediaAssetRepository,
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
    void uploadStoresImageOnS3AndReturnsStableUrl() {
        UUID actorId = UUID.randomUUID();
        UUID metadataId = UUID.randomUUID();
        UUID assetId = UUID.randomUUID();
        MockMultipartFile file = new MockMultipartFile(
                "file", "cover.png", "image/png", minimalPngBytes());

        when(s3Client.putObject(any(PutObjectRequest.class), any(RequestBody.class)))
                .thenReturn(PutObjectResponse.builder().eTag("etag-1").build());
        when(documentMetadataRepository.save(any(DocumentMetadata.class))).thenAnswer(invocation -> {
            DocumentMetadata metadata = invocation.getArgument(0);
            metadata.setId(metadataId);
            return metadata;
        });
        when(blogMediaAssetRepository.save(any(BlogMediaAsset.class))).thenAnswer(invocation -> {
            BlogMediaAsset asset = invocation.getArgument(0);
            asset.setId(assetId);
            return asset;
        });

        var response = service.upload(file, BlogMediaUsage.COVER, actorId);

        assertEquals("/api/v1/public/blog-media/" + assetId, response.url());
        assertEquals(BlogMediaType.IMAGE, response.mediaType());
        assertEquals(BlogMediaUsage.COVER, response.usage());

        ArgumentCaptor<PutObjectRequest> putCaptor = ArgumentCaptor.forClass(PutObjectRequest.class);
        verify(s3Client).putObject(putCaptor.capture(), any(RequestBody.class));
        assertTrue(putCaptor.getValue().key().startsWith("blog-media/" + actorId + "/"));
    }

    @Test
    void generatePublicUrlRequiresExistingAsset() {
        UUID assetId = UUID.randomUUID();
        when(blogMediaAssetRepository.findById(assetId)).thenReturn(Optional.empty());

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
