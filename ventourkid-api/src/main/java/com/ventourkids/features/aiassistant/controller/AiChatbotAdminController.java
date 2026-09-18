package com.ventourkids.features.aiassistant.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.aiassistant.dto.AiChatbotConfigResponse;
import com.ventourkids.features.aiassistant.dto.AiFaqEntryResponse;
import com.ventourkids.features.aiassistant.dto.CreateAiFaqEntryRequest;
import com.ventourkids.features.aiassistant.dto.UpdateAiChatbotConfigRequest;
import com.ventourkids.features.aiassistant.dto.UpdateAiFaqEntryRequest;
import com.ventourkids.features.aiassistant.event.AiKnowledgeReindexEvent;
import com.ventourkids.features.aiassistant.service.AiChatbotConfigService;
import com.ventourkids.features.aiassistant.service.AiFaqService;
import com.ventourkids.features.aiassistant.dto.AiKnowledgeChunkResponse;
import com.ventourkids.features.aiassistant.dto.AiKnowledgeDocumentResponse;
import com.ventourkids.features.aiassistant.dto.CreateAiKnowledgeChunkRequest;
import com.ventourkids.features.aiassistant.dto.UpdateAiKnowledgeChunkRequest;
import com.ventourkids.features.aiassistant.service.AiKnowledgeChunkService;
import com.ventourkids.features.aiassistant.service.AiKnowledgeDocumentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@Tag(name = "AI Chatbot Admin", description = "Admin management for chatbot configuration, FAQ and knowledge chunks")
@RestController
@RequestMapping("/api/v1/admin/ai-chatbot")
@RequiredArgsConstructor
public class AiChatbotAdminController {
    private final AiChatbotConfigService chatbotConfigService;
    private final AiFaqService faqService;
    private final AiKnowledgeChunkService knowledgeChunkService;
    private final AiKnowledgeDocumentService knowledgeDocumentService;
    private final ApplicationEventPublisher eventPublisher;

    @GetMapping("/config")
    @PreAuthorize("hasAuthority('AI_CHATBOT_MANAGE')")
    @Operation(summary = "Get chatbot configuration")
    public ApiResponse<AiChatbotConfigResponse> getConfig() {
        return ApiResponse.success("Chatbot configuration retrieved successfully", chatbotConfigService.getAdminConfig());
    }

    @PutMapping("/config")
    @PreAuthorize("hasAuthority('AI_CHATBOT_MANAGE')")
    @Operation(summary = "Update chatbot configuration")
    public ApiResponse<AiChatbotConfigResponse> updateConfig(
            Authentication authentication,
            @Valid @RequestBody UpdateAiChatbotConfigRequest request) {
        return ApiResponse.success("Chatbot configuration updated successfully",
                chatbotConfigService.updateConfig(actorId(authentication), request));
    }

    @GetMapping("/faqs")
    @PreAuthorize("hasAuthority('AI_CHATBOT_MANAGE')")
    @Operation(summary = "List chatbot FAQ entries")
    public ApiResponse<List<AiFaqEntryResponse>> listFaqs() {
        return ApiResponse.success("Chatbot FAQ entries retrieved successfully", faqService.listAll());
    }

    @PostMapping("/faqs")
    @PreAuthorize("hasAuthority('AI_CHATBOT_MANAGE')")
    @Operation(summary = "Create chatbot FAQ entry")
    public ApiResponse<AiFaqEntryResponse> createFaq(@Valid @RequestBody CreateAiFaqEntryRequest request) {
        return ApiResponse.success("Chatbot FAQ entry created successfully", faqService.create(request));
    }

    @PutMapping("/faqs/{id}")
    @PreAuthorize("hasAuthority('AI_CHATBOT_MANAGE')")
    @Operation(summary = "Update chatbot FAQ entry")
    public ApiResponse<AiFaqEntryResponse> updateFaq(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateAiFaqEntryRequest request) {
        return ApiResponse.success("Chatbot FAQ entry updated successfully", faqService.update(id, request));
    }

    @DeleteMapping("/faqs/{id}")
    @PreAuthorize("hasAuthority('AI_CHATBOT_MANAGE')")
    @Operation(summary = "Delete chatbot FAQ entry")
    public ApiResponse<Void> deleteFaq(@PathVariable UUID id) {
        faqService.delete(id);
        return ApiResponse.success("Chatbot FAQ entry deleted successfully", null);
    }

    @GetMapping("/chunks")
    @PreAuthorize("hasAuthority('AI_CHATBOT_MANAGE')")
    @Operation(summary = "List knowledge base chunks")
    public ApiResponse<List<AiKnowledgeChunkResponse>> listKnowledgeChunks() {
        return ApiResponse.success("Knowledge chunks retrieved successfully", knowledgeChunkService.listAll());
    }

    @GetMapping("/documents")
    @PreAuthorize("hasAuthority('AI_CHATBOT_MANAGE')")
    @Operation(summary = "List RAG knowledge documents and their document metadata ids")
    public ApiResponse<List<AiKnowledgeDocumentResponse>> listKnowledgeDocuments() {
        return ApiResponse.success("Knowledge documents retrieved successfully", knowledgeDocumentService.listAll());
    }

    @PostMapping("/chunks")
    @PreAuthorize("hasAuthority('AI_CHATBOT_MANAGE')")
    @Operation(summary = "Create knowledge base chunk")
    public ApiResponse<AiKnowledgeChunkResponse> createKnowledgeChunk(
            Authentication authentication,
            @Valid @RequestBody CreateAiKnowledgeChunkRequest request) {
        return ApiResponse.success("Knowledge chunk created successfully",
                knowledgeChunkService.create(actorId(authentication), request));
    }

    @PutMapping("/chunks/{id}")
    @PreAuthorize("hasAuthority('AI_CHATBOT_MANAGE')")
    @Operation(summary = "Update knowledge base chunk")
    public ApiResponse<AiKnowledgeChunkResponse> updateKnowledgeChunk(
            Authentication authentication,
            @PathVariable UUID id,
            @Valid @RequestBody UpdateAiKnowledgeChunkRequest request) {
        return ApiResponse.success("Knowledge chunk updated successfully",
                knowledgeChunkService.update(id, actorId(authentication), request));
    }

    @DeleteMapping("/chunks/{id}")
    @PreAuthorize("hasAuthority('AI_CHATBOT_MANAGE')")
    @Operation(summary = "Delete knowledge base chunk")
    public ApiResponse<Void> deleteKnowledgeChunk(@PathVariable UUID id) {
        knowledgeChunkService.delete(id);
        return ApiResponse.success("Knowledge chunk deleted successfully", null);
    }

    @PostMapping(value = "/chunks/import-markdown", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('AI_CHATBOT_MANAGE')")
    @Operation(summary = "Import markdown into knowledge chunks (stable sourceRef = file name slug; re-import replaces same source)")
    public ApiResponse<Integer> importMarkdownChunks(
            Authentication authentication,
            @RequestPart("file") MultipartFile file,
            @RequestPart(value = "sourceRef", required = false) String sourceRef) throws java.io.IOException {
        if (file == null || file.isEmpty()) {
            throw new com.ventourkids.common.exception.AppException(
                    "AI_KB_UPLOAD_INVALID", "Knowledge file is required", org.springframework.http.HttpStatus.BAD_REQUEST);
        }
        String originalName = file.getOriginalFilename() != null ? file.getOriginalFilename().trim() : "import.md";
        if (!originalName.toLowerCase(java.util.Locale.ROOT).endsWith(".md")) {
            throw new com.ventourkids.common.exception.AppException(
                    "AI_KB_UPLOAD_INVALID", "Only markdown (.md) files are supported", org.springframework.http.HttpStatus.BAD_REQUEST);
        }
        String sectionName = originalName.substring(0, originalName.length() - 3);
        String resolvedSourceRef = (sourceRef != null && !sourceRef.isBlank()) ? sourceRef : sectionName;
        byte[] bytes = file.getBytes();
        List<String> lines = new String(bytes, java.nio.charset.StandardCharsets.UTF_8).lines().toList();
        var documentMetadata = knowledgeDocumentService.createMarkdownDocument(
                bytes,
                originalName,
                file.getContentType(),
                resolvedSourceRef,
                actorId(authentication)
        );
        // Do not override markdown # headings with the file name — that forced one long
        // section slug and collided chunk_key values after the 64-char truncate.
        int imported = knowledgeChunkService.importFromMarkdown(
                lines,
                null,
                resolvedSourceRef,
                actorId(authentication),
                documentMetadata
        );
        return ApiResponse.success("Markdown imported into knowledge chunks successfully", imported);
    }

    @DeleteMapping("/documents/{id}")
    @PreAuthorize("hasAuthority('AI_CHATBOT_MANAGE')")
    @Operation(summary = "Remove RAG chunks linked to a document metadata id")
    public ApiResponse<Void> deleteKnowledgeDocument(@PathVariable UUID id) {
        knowledgeChunkService.deleteImportedChunksByDocumentMetadataId(id);
        return ApiResponse.success("Knowledge document chunks removed successfully", null);
    }

    @PostMapping("/reindex")
    @PreAuthorize("hasAuthority('AI_CHATBOT_MANAGE')")
    @Operation(summary = "Reindex chatbot knowledge base (full, or partial by documentMetadataId/sourceRef)")
    public ApiResponse<Void> reindexKnowledge(
            @org.springframework.web.bind.annotation.RequestParam(value = "documentMetadataId", required = false) UUID documentMetadataId,
            @org.springframework.web.bind.annotation.RequestParam(value = "documentId", required = false) UUID legacyDocumentId,
            @org.springframework.web.bind.annotation.RequestParam(value = "sourceRef", required = false) String sourceRef) {
        UUID effectiveDocumentMetadataId = documentMetadataId != null ? documentMetadataId : legacyDocumentId;
        if (effectiveDocumentMetadataId != null) {
            eventPublisher.publishEvent(
                    AiKnowledgeReindexEvent.byDocumentMetadataId(effectiveDocumentMetadataId, List.of()));
            return ApiResponse.success("Knowledge document partial reindex triggered successfully", null);
        }
        if (sourceRef != null && !sourceRef.isBlank()) {
            eventPublisher.publishEvent(
                    AiKnowledgeReindexEvent.bySourceRef(
                            AiKnowledgeChunkService.normalizeSourceRef(sourceRef),
                            List.of()));
            return ApiResponse.success("Knowledge base partial reindex triggered successfully", null);
        }
        eventPublisher.publishEvent(AiKnowledgeReindexEvent.full(true));
        return ApiResponse.success("Knowledge base reindex triggered successfully", null);
    }

    private UUID actorId(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }
}
