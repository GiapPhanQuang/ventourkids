package com.ventourkids.features.aiassistant.tool;

import com.ventourkids.features.aiassistant.model.AiChatAudience;
import com.ventourkids.features.aiassistant.model.AiQueryClientContext;
import com.ventourkids.management.tourcatalog.service.PublicTourPackageService;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Counts published public tour packages — no PII, guest-safe.
 */
@Component
@Order(100)
public class PublicTourCountDataTool implements AiDataTool {
    public static final String CODE = "PUBLIC_TOUR_COUNT";

    private static final Pattern MATCH_PATTERN = Pattern.compile(
            "(co\\s+)?(bao\\s+nhiieu|may|nhieu)\\s+(goi\\s+)?tour(\\s+cong\\s+khai)?"
                    + "|(bao\\s+nhiieu|so)\\s+(goi\\s+)?tour(\\s+cong\\s+khai)?"
                    + "|(co\\s+)?may\\s+goi\\s+tour"
                    + "|how\\s+many\\s+(public\\s+)?tour(\\s+packages?)?",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );

    /** Scoped booking/parent questions must not fall through to public catalog count. */
    private static final Pattern SCOPED_EXCLUDE_PATTERN = Pattern.compile(
            "con\\s+toi|cua\\s+con|be\\s+toi|truong\\s+toi|cua\\s+truong|yeu\\s+cau|don\\s+(dat|tour)|booking.*cua|trang\\s+thai.*(cua\\s+toi|truong)",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );

    private final PublicTourPackageService publicTourPackageService;

    public PublicTourCountDataTool(PublicTourPackageService publicTourPackageService) {
        this.publicTourPackageService = publicTourPackageService;
    }

    @Override
    public String code() {
        return CODE;
    }

    @Override
    public Set<AiChatAudience> supportedAudiences() {
        return EnumSet.allOf(AiChatAudience.class);
    }

    @Override
    public boolean matches(String question) {
        String normalized = AiQuestionNormalizer.normalize(question);
        if (normalized.isEmpty() || normalized.length() > 200) {
            return false;
        }
        if (SCOPED_EXCLUDE_PATTERN.matcher(normalized).find()) {
            return false;
        }
        return MATCH_PATTERN.matcher(normalized).find();
    }

    @Override
    public AiDataToolResult execute(AiQueryClientContext context) {
        long count = publicTourPackageService.countPublished();
        return new AiDataToolResult(
                CODE,
                Map.of("publishedPackageCount", count),
                "publishedPackageCount=" + count
                        + " (chi gom goi tour trang thai PUBLISHED, tai thoi diem truy van; khong bao gom draft/archived)"
        );
    }
}
