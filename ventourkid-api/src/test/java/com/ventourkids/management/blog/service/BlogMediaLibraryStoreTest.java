package com.ventourkids.management.blog.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.management.admin.entity.SystemPolicy;
import com.ventourkids.management.admin.service.SystemPolicyJsonService;
import com.ventourkids.management.blog.dto.BlogMediaAssetJson;
import com.ventourkids.management.blog.entity.BlogMediaType;
import com.ventourkids.management.blog.entity.BlogMediaUsage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BlogMediaLibraryStoreTest {

    @Mock
    private SystemPolicyJsonService systemPolicyJsonService;

    private BlogMediaLibraryStore store;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        objectMapper.findAndRegisterModules();
        store = new BlogMediaLibraryStore(systemPolicyJsonService, objectMapper);
    }

    @Test
    void findById_returnsMatchingEntry() {
        UUID assetId = UUID.randomUUID();
        UUID metadataId = UUID.randomUUID();
        SystemPolicy policy = mediaLibraryPolicy(assetId, metadataId);

        when(systemPolicyJsonService.findByCategoryAndCode(BlogMediaLibraryStore.CATEGORY, BlogMediaLibraryStore.CODE))
                .thenReturn(Optional.of(policy));

        Optional<BlogMediaAssetJson> found = store.findById(assetId);

        assertThat(found).isPresent();
        assertThat(found.get().documentMetadataId()).isEqualTo(metadataId);
        assertThat(found.get().mediaType()).isEqualTo(BlogMediaType.IMAGE);
        assertThat(found.get().usage()).isEqualTo(BlogMediaUsage.COVER);
    }

    @Test
    void findById_returnsEmptyWhenPolicyMissing() {
        when(systemPolicyJsonService.findByCategoryAndCode(BlogMediaLibraryStore.CATEGORY, BlogMediaLibraryStore.CODE))
                .thenReturn(Optional.empty());

        assertThat(store.findById(UUID.randomUUID())).isEmpty();
    }

    @Test
    void append_persistsNewEntry() {
        UUID existingAssetId = UUID.randomUUID();
        UUID existingMetadataId = UUID.randomUUID();
        SystemPolicy policy = mediaLibraryPolicy(existingAssetId, existingMetadataId);
        when(systemPolicyJsonService.findByCategoryAndCode(BlogMediaLibraryStore.CATEGORY, BlogMediaLibraryStore.CODE))
                .thenReturn(Optional.of(policy));

        UUID newAssetId = UUID.randomUUID();
        UUID newMetadataId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        BlogMediaAssetJson newEntry = new BlogMediaAssetJson(
                newAssetId,
                newMetadataId,
                actorId,
                BlogMediaType.VIDEO,
                BlogMediaUsage.CONTENT,
                Instant.parse("2026-07-17T08:33:42.639891Z"));

        store.append(newEntry, actorId);

        ArgumentCaptor<com.fasterxml.jackson.databind.JsonNode> jsonCaptor =
                ArgumentCaptor.forClass(com.fasterxml.jackson.databind.JsonNode.class);
        verify(systemPolicyJsonService).writeJson(
                eq(BlogMediaLibraryStore.CATEGORY),
                eq(BlogMediaLibraryStore.CODE),
                eq(BlogMediaLibraryStore.NAME),
                eq("json"),
                jsonCaptor.capture(),
                eq(actorId));
        assertThat(jsonCaptor.getValue()).hasSize(2);
        assertThat(jsonCaptor.getValue().get(1).get("id").asText()).isEqualTo(newAssetId.toString());
    }

    private SystemPolicy mediaLibraryPolicy(UUID assetId, UUID metadataId) {
        SystemPolicy policy = new SystemPolicy();
        policy.setCategory(BlogMediaLibraryStore.CATEGORY);
        policy.setCode(BlogMediaLibraryStore.CODE);
        policy.setValueJsonb(objectMapper.createArrayNode().add(objectMapper.createObjectNode()
                .put("id", assetId.toString())
                .put("document_metadata_id", metadataId.toString())
                .put("uploaded_by", UUID.randomUUID().toString())
                .put("media_type", "IMAGE")
                .put("usage", "COVER")
                .put("created_at", "2026-07-17T08:33:42.639891Z")));
        return policy;
    }
}
