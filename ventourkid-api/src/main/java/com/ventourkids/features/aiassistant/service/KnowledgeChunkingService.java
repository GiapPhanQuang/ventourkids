package com.ventourkids.features.aiassistant.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.aiassistant.config.AiProperties;
import com.ventourkids.features.aiassistant.entity.AiKnowledgeDocument;
import com.ventourkids.features.aiassistant.model.KnowledgeChunk;
import com.ventourkids.features.aiassistant.repository.AiKnowledgeDocumentRepository;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses the approved VentourKids knowledge base markdown into semantic Q&A chunks.
 */
@Service
public class KnowledgeChunkingService {
    private static final Pattern QUESTION_HEADING = Pattern.compile("^##\\s+Q\\d*:\\s*(.+)$");
    private static final Pattern ANSWER_PREFIX = Pattern.compile("^\\*\\*A:\\*\\*\\s*(.*)$");
    private static final String PLACEHOLDER_MARKER = "placeholder answer representing approved";

    private static final Map<String, List<String>> SECTION_AUDIENCE = Map.ofEntries(
            Map.entry("About VentourKids", List.of("guest", "parent", "school_representative")),
            Map.entry("Guest FAQ", List.of("guest")),
            Map.entry("School Representative FAQ", List.of("school_representative")),
            Map.entry("Parent FAQ", List.of("parent")),
            Map.entry("Safety", List.of("parent", "school_representative")),
            Map.entry("Policies", List.of("guest", "parent", "school_representative"))
    );

    private final AiProperties aiProperties;
    private final ResourceLoader resourceLoader;
    private final AiKnowledgeDocumentRepository knowledgeDocumentRepository;

    public KnowledgeChunkingService(
            AiProperties aiProperties,
            ResourceLoader resourceLoader,
            AiKnowledgeDocumentRepository knowledgeDocumentRepository) {
        this.aiProperties = aiProperties;
        this.resourceLoader = resourceLoader;
        this.knowledgeDocumentRepository = knowledgeDocumentRepository;
    }

    /**
     * Loads and parses approved chunks from the default knowledge base and uploaded markdown files.
     */
    public List<KnowledgeChunk> loadApprovedChunks() {
        List<KnowledgeChunk> chunks = new ArrayList<>(loadClasspathChunks());
        chunks.addAll(loadUploadedDocumentChunks());
        return chunks;
    }

    private List<KnowledgeChunk> loadClasspathChunks() {
        String location = aiProperties.knowledgeBase().classpathLocation();
        Resource resource = resourceLoader.getResource(location);
        if (!resource.exists()) {
            throw new AppException("AI_KB_NOT_LOADED", "Knowledge base resource not found: " + location,
                    HttpStatus.SERVICE_UNAVAILABLE);
        }

        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8))) {
            return parseMarkdown(reader.lines().toList());
        } catch (IOException exception) {
            throw new AppException("AI_KB_NOT_LOADED", "Failed to read knowledge base", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    private List<KnowledgeChunk> loadUploadedDocumentChunks() {
        List<KnowledgeChunk> chunks = new ArrayList<>();
        for (AiKnowledgeDocument document : knowledgeDocumentRepository.findAllByActiveTrueOrderByCreatedAtDesc()) {
            Path path = Path.of(document.getStoragePath());
            if (!Files.exists(path)) {
                continue;
            }
            try {
                List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);
                String sectionName = stripExtension(document.getOriginalFileName());
                chunks.addAll(parseMarkdown(lines, sectionName));
            } catch (IOException exception) {
                throw new AppException("AI_KB_NOT_LOADED", "Failed to read uploaded knowledge document: "
                        + document.getOriginalFileName(), HttpStatus.SERVICE_UNAVAILABLE);
            }
        }
        return chunks;
    }

    List<KnowledgeChunk> parseMarkdown(List<String> lines) {
        return parseMarkdown(lines, null);
    }

    List<KnowledgeChunk> parseMarkdown(List<String> lines, String sectionOverride) {
        List<KnowledgeChunk> chunks = new ArrayList<>();
        Map<String, Integer> sectionCounters = new LinkedHashMap<>();

        String currentSection = sectionOverride != null ? sectionOverride : "General";
        String pendingQuestion = null;
        StringBuilder answerBuilder = new StringBuilder();

        for (String rawLine : lines) {
            String line = rawLine.trim();
            if (!StringUtils.hasText(line)) {
                continue;
            }

            if (line.startsWith("# ") && !line.startsWith("## ") && sectionOverride == null) {
                flushChunk(chunks, sectionCounters, currentSection, pendingQuestion, answerBuilder);
                pendingQuestion = null;
                answerBuilder.setLength(0);
                currentSection = line.substring(2).trim();
                continue;
            }

            Matcher questionMatcher = QUESTION_HEADING.matcher(line);
            if (questionMatcher.matches()) {
                flushChunk(chunks, sectionCounters, currentSection, pendingQuestion, answerBuilder);
                answerBuilder.setLength(0);
                pendingQuestion = questionMatcher.group(1).trim();
                continue;
            }

            Matcher answerMatcher = ANSWER_PREFIX.matcher(line);
            if (answerMatcher.matches() && pendingQuestion != null) {
                if (answerBuilder.length() > 0) {
                    answerBuilder.append(' ');
                }
                answerBuilder.append(answerMatcher.group(1).trim());
            }
        }

        flushChunk(chunks, sectionCounters, currentSection, pendingQuestion, answerBuilder);
        return chunks;
    }

    private void flushChunk(
            List<KnowledgeChunk> chunks,
            Map<String, Integer> sectionCounters,
            String section,
            String question,
            StringBuilder answerBuilder) {
        if (!StringUtils.hasText(question)) {
            return;
        }

        String answer = answerBuilder.toString().trim();
        if (!StringUtils.hasText(answer)) {
            return;
        }

        boolean placeholder = answer.toLowerCase(Locale.ROOT).contains(PLACEHOLDER_MARKER);
        if (aiProperties.knowledgeBase().excludePlaceholders() && placeholder) {
            return;
        }

        int index = sectionCounters.merge(section, 1, Integer::sum);
        String chunkId = slugify(section) + "-" + String.format("%03d", index);
        List<String> audience = SECTION_AUDIENCE.getOrDefault(section, List.of("guest", "parent", "school_representative"));
        String content = buildChunkContent(section, audience, question, answer);

        chunks.add(new KnowledgeChunk(chunkId, section, audience, question, answer, content, placeholder));
    }

    private String buildChunkContent(String section, List<String> audience, String question, String answer) {
        return "[Section: " + section + " | Audience: " + String.join(", ", audience) + "]\n"
                + "Q: " + question + "\n"
                + "A: " + answer;
    }

    private String slugify(String value) {
        String normalized = Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-|-$", "");
        return normalized.isBlank() ? "general" : normalized;
    }

    private String stripExtension(String fileName) {
        int dotIndex = fileName.lastIndexOf('.');
        return dotIndex > 0 ? fileName.substring(0, dotIndex) : fileName;
    }
}
