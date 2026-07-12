package com.ventourkids.features.roster.service;

import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Normalizes class names so equivalent user-entered labels map to one database key.
 */
@Component
public class ClassNameNormalizer {
    /**
     * Normalizes a class name for lookup.
     *
     * @param className raw class name
     * @return uppercase normalized class key
     */
    public String normalize(String className) {
        if (className == null) {
            return "";
        }
        String value = Normalizer.normalize(className.trim(), Normalizer.Form.NFKC);
        value = value.replaceAll("\\s+", "");
        return value.replace("–", "-").replace("—", "-").toLowerCase(Locale.ROOT);
    }
}
