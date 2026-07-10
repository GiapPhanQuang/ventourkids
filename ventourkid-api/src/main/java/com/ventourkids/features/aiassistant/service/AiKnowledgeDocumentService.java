package com.ventourkids.features.aiassistant.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.aiassistant.config.AiProperties;
import com.ventourkids.features.aiassistant.dto.AiKnowledgeDocumentResponse;
import com.ventourkids.features.aiassistant.entity.AiKnowledgeDocument;
import com.ventourkids.features.aiassistant.repository.AiKnowledgeDocumentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AiKnowledgeDocumentService {
    private final AiKnowledgeDocumentRepository knowledgeDocumentRepository;
    private final AiProperties aiProperties;
    private final AiKnowledgeChunkService knowledgeChunkService;

    @Transactional(readOnly = true)
    public List<AiKnowledgeDocumentResponse> listAll() {
        return knowledgeDocumentRepository.findAllByActiveTrueOrderByCreatedAtDesc().stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public AiKnowledgeDocumentResponse upload(UUID actorId, MultipartFile file) {
        validateMarkdownFile(file);

        try {
            Path uploadDir = Path.of(aiProperties.knowledgeBase().uploadDirectory()).toAbsolutePath().normalize();
            Files.createDirectories(uploadDir);

            String storedFileName = UUID.randomUUID() + "-" + sanitizeFileName(file.getOriginalFilename());
            Path targetPath = uploadDir.resolve(storedFileName).normalize();
            if (!targetPath.startsWith(uploadDir)) {
                throw new AppException("AI_KB_UPLOAD_INVALID", "Invalid upload path", HttpStatus.BAD_REQUEST);
            }

            Files.copy(file.getInputStream(), targetPath, StandardCopyOption.REPLACE_EXISTING);

            AiKnowledgeDocument document = new AiKnowledgeDocument();
            document.setOriginalFileName(file.getOriginalFilename().trim());
            document.setStoragePath(targetPath.toString());
            document.setUploadedBy(actorId);
            document.setActive(true);

            AiKnowledgeDocument saved = knowledgeDocumentRepository.save(document);
            List<String> lines = Files.readAllLines(targetPath, StandardCharsets.UTF_8);
            String sectionName = stripExtension(file.getOriginalFilename().trim());
            knowledgeChunkService.importFromMarkdown(
                    lines,
                    sectionName,
                    saved.getId().toString(),
                    actorId
            );
            return toResponse(saved);
        } catch (IOException exception) {
            throw new AppException("AI_KB_UPLOAD_FAILED", "Failed to store knowledge document", HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @Transactional
    public void delete(UUID id) {
        AiKnowledgeDocument document = knowledgeDocumentRepository.findById(id)
                .orElseThrow(() -> new AppException("AI_KB_DOCUMENT_NOT_FOUND", "Knowledge document not found", HttpStatus.NOT_FOUND));

        document.setActive(false);
        knowledgeDocumentRepository.save(document);
        knowledgeChunkService.deleteImportedChunks(document.getId().toString());

        try {
            Path path = Path.of(document.getStoragePath());
            Files.deleteIfExists(path);
        } catch (IOException exception) {
            throw new AppException("AI_KB_DELETE_FAILED", "Failed to delete knowledge document file", HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    private String stripExtension(String fileName) {
        int dotIndex = fileName.lastIndexOf('.');
        return dotIndex > 0 ? fileName.substring(0, dotIndex) : fileName;
    }

    @Transactional(readOnly = true)
    public List<Path> listActiveDocumentPaths() {
        return knowledgeDocumentRepository.findAllByActiveTrueOrderByCreatedAtDesc().stream()
                .map(document -> Path.of(document.getStoragePath()))
                .filter(Files::exists)
                .toList();
    }

    private void validateMarkdownFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new AppException("AI_KB_UPLOAD_INVALID", "Knowledge file is required", HttpStatus.BAD_REQUEST);
        }
        String originalName = file.getOriginalFilename();
        if (!StringUtils.hasText(originalName) || !originalName.toLowerCase(Locale.ROOT).endsWith(".md")) {
            throw new AppException("AI_KB_UPLOAD_INVALID", "Only markdown (.md) files are supported", HttpStatus.BAD_REQUEST);
        }
    }

    private String sanitizeFileName(String originalName) {
        return originalName.replaceAll("[^a-zA-Z0-9._-]", "_");
    }

    private AiKnowledgeDocumentResponse toResponse(AiKnowledgeDocument document) {
        return new AiKnowledgeDocumentResponse(
                document.getId(),
                document.getOriginalFileName(),
                document.isActive(),
                document.getCreatedAt(),
                document.getUpdatedAt()
        );
    }
}
