package com.ventourkids.features.contact.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.contact.dto.ContactSiteAdminResponse;
import com.ventourkids.features.contact.dto.ContactSiteConfigJson;
import com.ventourkids.features.contact.dto.ContactSitePublicResponse;
import com.ventourkids.features.contact.dto.UpdateContactSiteRequest;
import com.ventourkids.management.admin.entity.SystemPolicy;
import com.ventourkids.management.admin.service.SystemPolicyJsonService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class ContactSiteConfigService {

    public static final String CONTACT_SITE_CODE = "CONTACT_SITE";
    public static final String PUBLIC_SITE_CATEGORY = "PUBLIC_SITE";

    private static final Pattern PHONE_PATTERN = Pattern.compile("^[+0-9()\\s.-]{0,50}$");

    private final SystemPolicyJsonService systemPolicyJsonService;
    private final ObjectMapper objectMapper;

    @Transactional(readOnly = true)
    public ContactSitePublicResponse getPublicConfig() {
        ContactSiteConfigJson config = loadConfig();
        return toPublic(config);
    }

    @Transactional(readOnly = true)
    public ContactSiteAdminResponse getAdminConfig() {
        return systemPolicyJsonService.findByCode(CONTACT_SITE_CODE)
                .map(this::toAdminResponse)
                .orElseGet(() -> toAdminResponse(null, ContactSiteConfigJson.defaults()));
    }

    @Transactional
    public ContactSiteAdminResponse updateConfig(UUID actorId, UpdateContactSiteRequest request) {
        validatePhone(request.phone());
        validateOptionalEmail(request.supportEmail(), "supportEmail");
        validateOptionalEmail(request.privacyEmail(), "privacyEmail");

        ContactSiteConfigJson config = new ContactSiteConfigJson(
                trim(request.email()),
                trimToEmpty(request.phone()),
                trim(request.address()),
                trimToEmpty(request.workingHours()),
                trimToEmpty(request.supportEmail()),
                trimToEmpty(request.privacyEmail()),
                trimToEmpty(request.introText()),
                request.formEnabled() == null || request.formEnabled()
        );
        config = ContactSiteConfigJson.mergeWithDefaults(config);

        SystemPolicy saved = systemPolicyJsonService.writeJson(
                PUBLIC_SITE_CATEGORY,
                CONTACT_SITE_CODE,
                "Public Contact Site Config",
                config.email(),
                config.toJsonNode(objectMapper),
                actorId
        );
        return toAdminResponse(saved);
    }

    private ContactSiteConfigJson loadConfig() {
        return systemPolicyJsonService.readAs(CONTACT_SITE_CODE, ContactSiteConfigJson.class)
                .map(ContactSiteConfigJson::mergeWithDefaults)
                .orElseGet(ContactSiteConfigJson::defaults);
    }

    private void validatePhone(String phone) {
        if (!StringUtils.hasText(phone)) {
            return;
        }
        if (!PHONE_PATTERN.matcher(phone.trim()).matches()) {
            throw new AppException(
                    "CONTACT_VALIDATION",
                    "phone contains invalid characters",
                    HttpStatus.BAD_REQUEST);
        }
    }

    private void validateOptionalEmail(String email, String field) {
        if (!StringUtils.hasText(email)) {
            return;
        }
        if (!email.trim().contains("@") || email.trim().endsWith("@")) {
            throw new AppException(
                    "CONTACT_VALIDATION",
                    field + " must be a valid email",
                    HttpStatus.BAD_REQUEST);
        }
    }

    private ContactSitePublicResponse toPublic(ContactSiteConfigJson config) {
        return new ContactSitePublicResponse(
                config.email(),
                config.phone(),
                config.address(),
                config.workingHours(),
                config.supportEmail(),
                config.privacyEmail(),
                config.introText(),
                Boolean.TRUE.equals(config.formEnabled())
        );
    }

    private ContactSiteAdminResponse toAdminResponse(SystemPolicy policy) {
        ContactSiteConfigJson config = ContactSiteConfigJson.fromJsonNode(
                policy.getValueJsonb(), objectMapper);
        return toAdminResponse(policy, config);
    }

    private ContactSiteAdminResponse toAdminResponse(SystemPolicy policy, ContactSiteConfigJson config) {
        return new ContactSiteAdminResponse(
                policy != null ? policy.getId() : null,
                config.email(),
                config.phone(),
                config.address(),
                config.workingHours(),
                config.supportEmail(),
                config.privacyEmail(),
                config.introText(),
                Boolean.TRUE.equals(config.formEnabled()),
                policy != null && policy.getUpdatedAt() != null ? policy.getUpdatedAt() : Instant.now()
        );
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }

    private static String trimToEmpty(String value) {
        return value == null ? "" : value.trim();
    }

}
