package com.ventourkids.features.contact.dto;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * JSON stored in {@code system_policies.value_jsonb} for code {@code CONTACT_SITE}.
 */
public record ContactSiteConfigJson(
        String email,
        String phone,
        String address,
        String workingHours,
        String supportEmail,
        String privacyEmail,
        String introText,
        Boolean formEnabled
) {
    public static ContactSiteConfigJson defaults() {
        return new ContactSiteConfigJson(
                "hello@ventourkids.vn",
                "",
                "Hà Nội, Việt Nam",
                "T2–T6, 08:00–17:30",
                "support@ventourkids.vn",
                "privacy@ventourkids.vn",
                "Liên hệ đội ngũ VentourKids để tư vấn tour trải nghiệm cho nhà trường.",
                true
        );
    }

    public static ContactSiteConfigJson fromJsonNode(JsonNode node, ObjectMapper objectMapper) {
        if (node == null || node.isNull() || !node.isObject()) {
            return defaults();
        }
        ContactSiteConfigJson parsed = objectMapper.convertValue(node, ContactSiteConfigJson.class);
        return mergeWithDefaults(parsed);
    }

    public static ContactSiteConfigJson mergeWithDefaults(ContactSiteConfigJson parsed) {
        ContactSiteConfigJson d = defaults();
        if (parsed == null) {
            return d;
        }
        return new ContactSiteConfigJson(
                blankToDefault(parsed.email(), d.email()),
                parsed.phone() != null ? parsed.phone() : d.phone(),
                blankToDefault(parsed.address(), d.address()),
                blankToDefault(parsed.workingHours(), d.workingHours()),
                blankToDefault(parsed.supportEmail(), d.supportEmail()),
                blankToDefault(parsed.privacyEmail(), d.privacyEmail()),
                blankToDefault(parsed.introText(), d.introText()),
                parsed.formEnabled() != null ? parsed.formEnabled() : d.formEnabled()
        );
    }

    public JsonNode toJsonNode(ObjectMapper objectMapper) {
        return objectMapper.valueToTree(this);
    }

    private static String blankToDefault(String value, String fallback) {
        return value != null && !value.isBlank() ? value.trim() : fallback;
    }
}
