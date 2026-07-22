package com.ventourkids.management.blog.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.ventourkids.management.admin.service.SystemPolicyJsonService;
import com.ventourkids.management.blog.dto.BlogMediaAssetJson;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class BlogMediaLibraryStore {

    public static final String CATEGORY = "BLOG";
    public static final String CODE = "MEDIA_LIBRARY";
    public static final String NAME = "Blog Media Library";

    private final SystemPolicyJsonService systemPolicyJsonService;
    private final ObjectMapper objectMapper;

    @Transactional(readOnly = true)
    public Optional<BlogMediaAssetJson> findById(UUID assetId) {
        return loadEntries().stream()
                .filter(entry -> assetId.equals(entry.id()))
                .findFirst();
    }

    @Transactional
    public BlogMediaAssetJson append(BlogMediaAssetJson entry, UUID actorId) {
        List<BlogMediaAssetJson> entries = new ArrayList<>(loadEntries());
        entries.add(entry);
        persist(entries, actorId);
        return entry;
    }

    private List<BlogMediaAssetJson> loadEntries() {
        return systemPolicyJsonService.findByCategoryAndCode(CATEGORY, CODE)
                .map(policy -> parseEntries(policy.getValueJsonb()))
                .orElseGet(List::of);
    }

    private List<BlogMediaAssetJson> parseEntries(JsonNode node) {
        if (node == null || node.isNull() || !node.isArray()) {
            return List.of();
        }
        List<BlogMediaAssetJson> entries = new ArrayList<>();
        for (JsonNode item : node) {
            entries.add(objectMapper.convertValue(item, BlogMediaAssetJson.class));
        }
        return entries;
    }

    private void persist(List<BlogMediaAssetJson> entries, UUID actorId) {
        ArrayNode array = objectMapper.createArrayNode();
        for (BlogMediaAssetJson entry : entries) {
            array.add(objectMapper.valueToTree(entry));
        }
        systemPolicyJsonService.writeJson(CATEGORY, CODE, NAME, "json", array, actorId);
    }
}
