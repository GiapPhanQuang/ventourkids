package com.ventourkids.features.aiassistant.service;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Blocks sensitive domains (medical diagnosis, legal advice) outside approved KB scope.
 */
@Service
public class AiGuardrailService {
    private static final Pattern MEDICAL_PATTERN = Pattern.compile(
            "(chan doan|dieu tri|thuoc gi|lieu luong|co bi benh|kham benh|toa thuoc|chua khoi|tri benh)",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private static final Pattern LEGAL_PATTERN = Pattern.compile(
            "(tu van phap ly|kien ai|bi kien|trach nhiem phap ly|boi thuong phap ly)",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    public boolean isBlocked(String question) {
        if (!StringUtils.hasText(question)) {
            return false;
        }
        String normalized = normalize(question);
        return MEDICAL_PATTERN.matcher(normalized).find()
                || LEGAL_PATTERN.matcher(normalized).find();
    }

    private String normalize(String value) {
        return Normalizer.normalize(value.trim().toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .replace('đ', 'd');
    }
}
