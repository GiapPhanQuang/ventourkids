package com.ventourkids.features.booking.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.integration.openai.OpenAiChatClient;
import com.ventourkids.integration.openai.OpenAiProperties;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Extracts contract total / deposit from a signed PDF via OpenAI
 * (text layer first; Vision on rendered pages for scans).
 */
@Service
public class ContractAmountOcrService {

    private static final Logger log = LoggerFactory.getLogger(ContractAmountOcrService.class);
    private static final int MIN_TEXT_CHARS = 80;
    private static final int MAX_VISION_PAGES = 2;
    private static final float RENDER_DPI = 144f;

    private static final String SYSTEM_PROMPT = """
            Bạn là trợ lý đọc hợp đồng tham quan học sinh tiếng Việt.
            Trích tổng giá trị hợp đồng và tiền cọc (nếu có).
            Chỉ trả JSON thuần, không markdown:
            {"totalAmount":number|null,"depositAmount":number|null,"currency":"VND","confidence":0.0-1.0,"notes":"string"}
            Số tiền là số thập phân (không dấu phân cách nghìn). currency mặc định VND.
            Nếu không chắc, giảm confidence và để null cho field không đọc được.
            """;

    private final OpenAiChatClient openAiChatClient;
    private final OpenAiProperties openAiProperties;
    private final ObjectMapper objectMapper;

    public ContractAmountOcrService(
            OpenAiChatClient openAiChatClient,
            OpenAiProperties openAiProperties,
            ObjectMapper objectMapper) {
        this.openAiChatClient = openAiChatClient;
        this.openAiProperties = openAiProperties;
        this.objectMapper = objectMapper;
    }

    public ExtractionResult extract(byte[] pdfBytes, BigDecimal proposalTotal, BigDecimal proposalDeposit) {
        if (!openAiProperties.isConfigured()) {
            throw new AppException("AI_SERVICE_UNAVAILABLE",
                    "OpenAI API key is not configured — không thể quét số tiền hợp đồng",
                    HttpStatus.SERVICE_UNAVAILABLE);
        }
        if (pdfBytes == null || pdfBytes.length == 0) {
            throw new AppException("BKG_CONTRACT_OCR_EMPTY", "Signed PDF is empty", HttpStatus.BAD_REQUEST);
        }

        String userHint = buildUserHint(proposalTotal, proposalDeposit);
        try (PDDocument document = Loader.loadPDF(pdfBytes)) {
            String text = extractText(document);
            String raw;
            String mode;
            if (StringUtils.hasText(text) && text.replaceAll("\\s+", "").length() >= MIN_TEXT_CHARS) {
                mode = "TEXT";
                raw = openAiChatClient.generate(SYSTEM_PROMPT, userHint + "\n\n--- NỘI DUNG PDF ---\n" + truncate(text, 12000));
            } else {
                mode = "VISION";
                List<String> pages = renderPagesBase64(document);
                if (pages.isEmpty()) {
                    throw new AppException("BKG_CONTRACT_OCR_NO_PAGE",
                            "Không render được trang PDF để quét", HttpStatus.UNPROCESSABLE_ENTITY);
                }
                raw = openAiChatClient.generateWithImages(
                        SYSTEM_PROMPT,
                        userHint + "\nĐọc số tiền từ ảnh trang hợp đồng đính kèm.",
                        pages);
            }
            return parseResult(raw, mode);
        } catch (AppException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("Contract OCR failed: {}", ex.getMessage());
            throw new AppException("BKG_CONTRACT_OCR_FAILED",
                    "Không quét được số tiền từ hợp đồng: " + ex.getMessage(),
                    HttpStatus.UNPROCESSABLE_ENTITY);
        }
    }

    private static String buildUserHint(BigDecimal proposalTotal, BigDecimal proposalDeposit) {
        StringBuilder sb = new StringBuilder(
                "Trích tổng giá trị hợp đồng (tổng tiền) và tiền cọc nếu có. ");
        if (proposalTotal != null) {
            sb.append("Giá trị đề xuất trên hệ thống (chỉ để đối chiếu, không bắt buộc khớp): tổng ≈ ")
                    .append(proposalTotal);
            if (proposalDeposit != null) {
                sb.append(", cọc ≈ ").append(proposalDeposit);
            }
            sb.append(". ");
        }
        return sb.toString();
    }

    private static String extractText(PDDocument document) throws Exception {
        PDFTextStripper stripper = new PDFTextStripper();
        stripper.setSortByPosition(true);
        return stripper.getText(document);
    }

    private static List<String> renderPagesBase64(PDDocument document) throws Exception {
        PDFRenderer renderer = new PDFRenderer(document);
        int pages = Math.min(document.getNumberOfPages(), MAX_VISION_PAGES);
        List<String> out = new ArrayList<>();
        for (int i = 0; i < pages; i++) {
            BufferedImage image = renderer.renderImageWithDPI(i, RENDER_DPI, ImageType.RGB);
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            ImageIO.write(image, "png", baos);
            out.add(Base64.getEncoder().encodeToString(baos.toByteArray()));
        }
        return out;
    }

    ExtractionResult parseResult(String raw, String mode) {
        String json = unwrapJson(raw);
        try {
            Map<String, Object> map = objectMapper.readValue(json, new TypeReference<>() {});
            BigDecimal total = toAmount(map.get("totalAmount"));
            BigDecimal deposit = toAmount(map.get("depositAmount"));
            String currency = map.get("currency") != null ? String.valueOf(map.get("currency")).trim() : "VND";
            if (!StringUtils.hasText(currency)) {
                currency = "VND";
            }
            BigDecimal confidence = toAmount(map.get("confidence"));
            if (confidence == null) {
                confidence = BigDecimal.valueOf(0.5);
            }
            Map<String, Object> rawMap = new LinkedHashMap<>(map);
            rawMap.put("mode", mode);
            rawMap.put("rawResponse", raw);
            return new ExtractionResult(total, deposit, currency.toUpperCase(), confidence, rawMap);
        } catch (Exception ex) {
            log.warn("Failed to parse OCR JSON: {}", raw);
            Map<String, Object> rawMap = new LinkedHashMap<>();
            rawMap.put("mode", mode);
            rawMap.put("rawResponse", raw);
            rawMap.put("parseError", ex.getMessage());
            return new ExtractionResult(null, null, "VND", BigDecimal.ZERO, rawMap);
        }
    }

    private static String unwrapJson(String raw) {
        if (raw == null) {
            return "{}";
        }
        String trimmed = raw.trim();
        if (trimmed.startsWith("```")) {
            int start = trimmed.indexOf('{');
            int end = trimmed.lastIndexOf('}');
            if (start >= 0 && end > start) {
                return trimmed.substring(start, end + 1);
            }
        }
        int start = trimmed.indexOf('{');
        int end = trimmed.lastIndexOf('}');
        if (start >= 0 && end > start) {
            return trimmed.substring(start, end + 1);
        }
        return trimmed;
    }

    private static BigDecimal toAmount(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return BigDecimal.valueOf(number.doubleValue());
        }
        String text = String.valueOf(value).trim()
                .replace(" ", "")
                .replace(",", "");
        if (text.isEmpty() || "null".equalsIgnoreCase(text)) {
            return null;
        }
        try {
            return new BigDecimal(text);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static String truncate(String text, int max) {
        if (text == null || text.length() <= max) {
            return text;
        }
        return text.substring(0, max) + "\n…[truncated]";
    }

    public record ExtractionResult(
            BigDecimal totalAmount,
            BigDecimal depositAmount,
            String currency,
            BigDecimal confidence,
            Map<String, Object> rawJson) {
    }
}
