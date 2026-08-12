package com.ventourkids.features.aiassistant.service;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Detects lightweight chat intents that should not go through RAG.
 */
@Service
public class AiChatIntentService {
    public enum Intent {
        GREETING,
        POLITE,
        THANKS,
        GOODBYE
    }

    private static final Pattern GREETING_PATTERN = Pattern.compile(
            "^(xin\\s+)?chao(\\s+(ban|anh|chi|em|ad|admin|ventourkids))?[!?.…]*$|^(hi|hello|hey)(\\s+there)?[!?.…]*$",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private static final Pattern THANKS_PATTERN = Pattern.compile(
            "^(cam on|thanks|thank you|tks)[!?.…\\s]*(ban|nhieu|ad|admin)?[!?.…]*$",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private static final Pattern GOODBYE_PATTERN = Pattern.compile(
            "^(tam biet|hen gap lai|bye|goodbye|see you)[!?.…]*$",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private static final Pattern POLITE_PATTERN = Pattern.compile(
            "(lam\\s+phien|co\\s+the\\s+(hoi|nho|lam\\s+phien)|cho\\s+(em\\s+)?hoi|"
                    + "ban\\s+co\\s+the\\s+giup|giup\\s+(toi|minh)\\s+(voi|duoc)|"
                    + "xin\\s+phien|phien\\s+ban|"
                    + "toi\\s+hoi\\s+(ban|mot\\s+chut))",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private static final Pattern FACTUAL_QUERY_PATTERN = Pattern.compile(
            "(la gi|nhu the nao|quy trinh|chinh sach|dang\\s*k[yi]|dat tour|ventourkids|"
                    + "tai\\s+khoan|dang\\s+nhap|tao\\s+tai\\s+khoan|"
                    + "phu huynh|hoc sinh|nha truong|huong dan vien|diem danh|livestream|"
                    + "bao gia|chi phi|thanh toan|hoan tien|bao hiem)",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private static final Set<String> GREETING_EXACT = Set.of(
            "chao", "xin chao", "chao ban", "chao ad", "hi", "hello", "hey"
    );

    private static final Set<String> THANKS_EXACT = Set.of(
            "cam on", "cam on ban", "cam on nhieu", "thanks", "thank you"
    );

    private static final Set<String> GOODBYE_EXACT = Set.of(
            "tam biet", "bye", "goodbye"
    );

    public Optional<Intent> detect(String question) {
        if (!StringUtils.hasText(question)) {
            return Optional.empty();
        }
        String normalized = normalize(question);
        if (normalized.length() > 120) {
            return Optional.empty();
        }
        if (GREETING_EXACT.contains(normalized) || GREETING_PATTERN.matcher(normalized).matches()) {
            return Optional.of(Intent.GREETING);
        }
        if (POLITE_PATTERN.matcher(normalized).find() && !FACTUAL_QUERY_PATTERN.matcher(normalized).find()) {
            return Optional.of(Intent.POLITE);
        }
        if (THANKS_EXACT.contains(normalized) || THANKS_PATTERN.matcher(normalized).matches()) {
            return Optional.of(Intent.THANKS);
        }
        if (GOODBYE_EXACT.contains(normalized) || GOODBYE_PATTERN.matcher(normalized).matches()) {
            return Optional.of(Intent.GOODBYE);
        }
        return Optional.empty();
    }

    /**
     * Social / phatic questions that should get a friendly reply instead of KB fallback.
     */
    public boolean isConversational(String question) {
        if (!StringUtils.hasText(question)) {
            return false;
        }
        String normalized = normalize(question);
        if (normalized.length() > 120 || FACTUAL_QUERY_PATTERN.matcher(normalized).find()) {
            return false;
        }
        return detect(question).isPresent()
                || POLITE_PATTERN.matcher(normalized).find()
                || normalized.split("\\s+").length <= 8;
    }

    private String normalize(String value) {
        return Normalizer.normalize(value.trim().toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .replace('đ', 'd')
                .replaceAll("[!?.…]+", "")
                .replaceAll("\\s+", " ")
                .trim();
    }
}
