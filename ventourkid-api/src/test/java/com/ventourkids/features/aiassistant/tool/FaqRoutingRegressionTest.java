package com.ventourkids.features.aiassistant.tool;

import com.ventourkids.features.aiassistant.service.AiChatIntentService;
import com.ventourkids.management.tourcatalog.service.PublicTourPackageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;

/**
 * Every seeded FAQ question must reach FAQ/RAG — not polite intents or catalog tools.
 */
@ExtendWith(MockitoExtension.class)
class FaqRoutingRegressionTest {
    private static final Pattern FAQ_QUESTION = Pattern.compile("^## Q:\\s*(.+?)\\s*$", Pattern.MULTILINE);

    @Mock
    private PublicTourPackageService publicTourPackageService;

    private PublicTourSearchDataTool searchTool;
    private PublicTourDetailDataTool detailTool;
    private PublicTourCountDataTool countTool;
    private AiChatIntentService intentService;
    private List<String> faqQuestions;

    @BeforeEach
    void setUp() throws IOException {
        searchTool = new PublicTourSearchDataTool(publicTourPackageService);
        detailTool = new PublicTourDetailDataTool(publicTourPackageService);
        countTool = new PublicTourCountDataTool(publicTourPackageService);
        intentService = new AiChatIntentService();
        faqQuestions = loadFaqQuestions();
        assertTrue(faqQuestions.size() >= 40, "Expected full KB FAQ set, got " + faqQuestions.size());
        lenient().when(publicTourPackageService.searchPublic(any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(List.of());
    }

    @Test
    void allKnowledgeBaseFaqs_areNotStolenByIntentsOrTourTools() {
        List<String> failures = new ArrayList<>();
        for (String question : faqQuestions) {
            if (intentService.detect(question).isPresent()) {
                failures.add("INTENT steals: " + question + " -> " + intentService.detect(question).orElseThrow());
            }
            if (searchTool.matches(question)) {
                failures.add("SEARCH steals: " + question);
            }
            if (detailTool.matches(question)) {
                failures.add("DETAIL steals: " + question);
            }
            if (countTool.matches(question)) {
                failures.add("COUNT steals: " + question);
            }
        }
        assertTrue(failures.isEmpty(), "FAQ routing regressions:\n" + String.join("\n", failures));
    }

    private static List<String> loadFaqQuestions() throws IOException {
        try (InputStream in = FaqRoutingRegressionTest.class.getResourceAsStream(
                "/ai/VentourKids_AI_Knowledge_Base.md")) {
            if (in == null) {
                throw new IOException("Missing classpath resource ai/VentourKids_AI_Knowledge_Base.md");
            }
            String markdown = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            Matcher matcher = FAQ_QUESTION.matcher(markdown);
            List<String> questions = new ArrayList<>();
            while (matcher.find()) {
                questions.add(matcher.group(1).trim());
            }
            return questions;
        }
    }
}
