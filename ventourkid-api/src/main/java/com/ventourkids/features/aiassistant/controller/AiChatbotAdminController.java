package com.ventourkids.features.aiassistant.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.aiassistant.dto.AiChatbotConfigResponse;
import com.ventourkids.features.aiassistant.dto.AiFaqEntryResponse;
import com.ventourkids.features.aiassistant.dto.AiKnowledgeDocumentResponse;
import com.ventourkids.features.aiassistant.dto.CreateAiFaqEntryRequest;
import com.ventourkids.features.aiassistant.dto.UpdateAiChatbotConfigRequest;
import com.ventourkids.features.aiassistant.dto.UpdateAiFaqEntryRequest;
import com.ventourkids.features.aiassistant.service.AiChatbotConfigService;
import com.ventourkids.features.aiassistant.service.AiFaqService;
import com.ventourkids.features.aiassistant.service.AiKnowledgeDocumentService;
import com.ventourkids.features.aiassistant.service.KnowledgeBaseIndexer;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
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

@Tag(name = "AI Chatbot Admin", description = "Admin management for chatbot configuration, FAQ and knowledge documents")
@RestController
@RequestMapping("/api/v1/admin/ai-chatbot")
@RequiredArgsConstructor
public class AiChatbotAdminController {
    private final AiChatbotConfigService chatbotConfigService;
    private final AiFaqService faqService;
    private final AiKnowledgeDocumentService knowledgeDocumentService;
    private final KnowledgeBaseIndexer knowledgeBaseIndexer;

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

    @GetMapping("/knowledge")
    @PreAuthorize("hasAuthority('AI_CHATBOT_MANAGE')")
    @Operation(summary = "List uploaded knowledge documents")
    public ApiResponse<List<AiKnowledgeDocumentResponse>> listKnowledgeDocuments() {
        return ApiResponse.success("Knowledge documents retrieved successfully", knowledgeDocumentService.listAll());
    }

    @PostMapping(value = "/knowledge", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('AI_CHATBOT_MANAGE')")
    @Operation(summary = "Upload markdown knowledge document")
    public ApiResponse<AiKnowledgeDocumentResponse> uploadKnowledgeDocument(
            Authentication authentication,
            @RequestPart("file") MultipartFile file) {
        return ApiResponse.success("Knowledge document uploaded successfully",
                knowledgeDocumentService.upload(actorId(authentication), file));
    }

    @DeleteMapping("/knowledge/{id}")
    @PreAuthorize("hasAuthority('AI_CHATBOT_MANAGE')")
    @Operation(summary = "Delete uploaded knowledge document")
    public ApiResponse<Void> deleteKnowledgeDocument(@PathVariable UUID id) {
        knowledgeDocumentService.delete(id);
        return ApiResponse.success("Knowledge document deleted successfully", null);
    }

    @PostMapping("/reindex")
    @PreAuthorize("hasAuthority('AI_CHATBOT_MANAGE')")
    @Operation(summary = "Reindex chatbot knowledge base")
    public ApiResponse<Void> reindexKnowledge() {
        knowledgeBaseIndexer.reindex();
        return ApiResponse.success("Knowledge base reindex triggered successfully", null);
    }

    private UUID actorId(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }
}
