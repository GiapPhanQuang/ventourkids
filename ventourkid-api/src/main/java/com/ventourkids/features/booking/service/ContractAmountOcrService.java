package com.ventourkids.features.booking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.booking.config.ContractOcrProperties;
import com.ventourkids.integration.vietocr.VietOcrClient;
import com.ventourkids.integration.vietocr.VietOcrExtractAmountsResponse;
import com.ventourkids.integration.vietocr.VietOcrUnavailableException;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Extracts contract total / deposit from a signed PDF via internal VietOCR service
 * (PDF text layer first; rendered PNG pages for scans). When engine=off, prefill from proposal only.
 */
@Service
public class ContractAmountOcrService {

    private static final Logger log = LoggerFactory.getLogger(ContractAmountOcrService.class);

    private final ContractOcrProperties properties;
    private final VietOcrClient vietOcrClient;

    public ContractAmountOcrService(ContractOcrProperties properties, VietOcrClient vietOcrClient) {
        this.properties = properties;
        this.vietOcrClient = vietOcrClient;
    }

    public ExtractionResult extract(byte[] pdfBytes, BigDecimal proposalTotal, BigDecimal proposalDeposit) {
        if (properties.isOff()) {
            return proposalFallback(proposalTotal, proposalDeposit);
        }
        if (!properties.isVietOcr()) {
            throw new AppException(
                    "BKG_CONTRACT_OCR_DISABLED",
                    "Contract OCR engine is not configured (use vietocr or off)",
                    HttpStatus.SERVICE_UNAVAILABLE);
        }
        if (pdfBytes == null || pdfBytes.length == 0) {
            throw new AppException("BKG_CONTRACT_OCR_EMPTY", "Signed PDF is empty", HttpStatus.BAD_REQUEST);
        }

        try (PDDocument document = Loader.loadPDF(pdfBytes)) {
            String text = extractText(document);
            List<byte[]> pages = new ArrayList<>();
            if (!hasEnoughText(text)) {
                pages = renderPagesPng(document);
                if (pages.isEmpty()) {
                    throw new AppException(
                            "BKG_CONTRACT_OCR_NO_PAGE",
                            "Không render được trang PDF để quét",
                            HttpStatus.UNPROCESSABLE_ENTITY);
                }
            }
            VietOcrExtractAmountsResponse response = vietOcrClient.extractAmounts(
                    hasEnoughText(text) ? text : null,
                    pages,
                    proposalTotal,
                    proposalDeposit);
            return mapResponse(response, proposalTotal, proposalDeposit);
        } catch (AppException ex) {
            throw ex;
        } catch (VietOcrUnavailableException ex) {
            log.warn("VietOCR unavailable: {}", ex.getMessage());
            throw new AppException(
                    "BKG_CONTRACT_OCR_FAILED",
                    ex.getMessage(),
                    HttpStatus.SERVICE_UNAVAILABLE);
        } catch (Exception ex) {
            log.warn("Contract OCR failed: {}", ex.getMessage());
            throw new AppException(
                    "BKG_CONTRACT_OCR_FAILED",
                    "Không quét được số tiền từ hợp đồng: " + ex.getMessage(),
                    HttpStatus.UNPROCESSABLE_ENTITY);
        }
    }

    private boolean hasEnoughText(String text) {
        return StringUtils.hasText(text)
                && text.replaceAll("\\s+", "").length() >= properties.minTextChars();
    }

    private ExtractionResult proposalFallback(BigDecimal proposalTotal, BigDecimal proposalDeposit) {
        Map<String, Object> rawJson = new LinkedHashMap<>();
        rawJson.put("engine", "off");
        rawJson.put("mode", "PROPOSAL");
        rawJson.put("proposalHints", proposalHints(proposalTotal, proposalDeposit));
        rawJson.put("parseNotes", List.of("ocr_engine_off"));
        return new ExtractionResult(
                proposalTotal,
                proposalDeposit,
                "VND",
                BigDecimal.ZERO,
                rawJson);
    }

    ExtractionResult mapResponse(
            VietOcrExtractAmountsResponse response,
            BigDecimal proposalTotal,
            BigDecimal proposalDeposit) {
        String currency = StringUtils.hasText(response.currency())
                ? response.currency().trim().toUpperCase()
                : "VND";
        BigDecimal confidence = response.confidence() != null
                ? response.confidence()
                : BigDecimal.valueOf(0.5);

        Map<String, Object> rawJson = new LinkedHashMap<>();
        rawJson.put("engine", response.engine() != null ? response.engine() : "vietocr");
        rawJson.put("mode", response.mode());
        rawJson.put("rawText", truncate(response.rawText(), 12_000));
        rawJson.put("pageCount", response.pageCount());
        rawJson.put("proposalHints", response.proposalHints() != null
                ? response.proposalHints()
                : proposalHints(proposalTotal, proposalDeposit));
        rawJson.put("parseNotes", response.parseNotes());

        return new ExtractionResult(
                response.totalAmount(),
                response.depositAmount(),
                currency,
                confidence,
                rawJson);
    }

    private static Map<String, Object> proposalHints(BigDecimal proposalTotal, BigDecimal proposalDeposit) {
        Map<String, Object> hints = new LinkedHashMap<>();
        hints.put("proposalTotal", proposalTotal);
        hints.put("proposalDeposit", proposalDeposit);
        return hints;
    }

    private static String extractText(PDDocument document) throws Exception {
        PDFTextStripper stripper = new PDFTextStripper();
        stripper.setSortByPosition(true);
        return stripper.getText(document);
    }

    private List<byte[]> renderPagesPng(PDDocument document) throws Exception {
        PDFRenderer renderer = new PDFRenderer(document);
        int pages = Math.min(document.getNumberOfPages(), Math.max(properties.maxPages(), 1));
        List<byte[]> out = new ArrayList<>();
        float dpi = properties.renderDpi() > 0 ? properties.renderDpi() : 144f;
        for (int i = 0; i < pages; i++) {
            BufferedImage image = renderer.renderImageWithDPI(i, dpi, ImageType.RGB);
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            ImageIO.write(image, "png", baos);
            out.add(baos.toByteArray());
        }
        return out;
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
