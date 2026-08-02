package com.ventourkids.features.authorization.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.management.admin.entity.SystemPolicy;
import com.ventourkids.management.admin.repository.SystemPolicyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.net.URI;

/** Database-backed runtime configuration for public parent consent links. */
@Service
@RequiredArgsConstructor
public class ConsentConfigurationService {
    public static final String PUBLIC_BASE_URL_POLICY = "CONSENT_PUBLIC_BASE_URL";
    public static final String DEFAULT_PUBLIC_BASE_URL = "https://app.ventourkids.vn";

    private final SystemPolicyRepository systemPolicyRepository;

    @Transactional(readOnly = true)
    public String publicBaseUrl() {
        String configured = systemPolicyRepository.findByCode(PUBLIC_BASE_URL_POLICY)
                .map(SystemPolicy::getValueText)
                .orElseThrow(() -> new AppException("CONSENT_PUBLIC_URL_NOT_CONFIGURED",
                        "Consent public URL is not configured in system policies", HttpStatus.SERVICE_UNAVAILABLE));
        return normalizeAndValidate(configured);
    }

    public static String normalizeAndValidate(String value) {
        if (!StringUtils.hasText(value)) {
            throw new AppException("CONSENT_PUBLIC_URL_INVALID",
                    "Consent public URL must not be blank", HttpStatus.BAD_REQUEST);
        }
        try {
            String normalized = value.trim().replaceAll("/+$", "");
            URI uri = URI.create(normalized);
            String scheme = uri.getScheme();
            String path = uri.getPath();
            if (!("https".equalsIgnoreCase(scheme) || "http".equalsIgnoreCase(scheme))
                    || !StringUtils.hasText(uri.getHost())
                    || (StringUtils.hasText(path) && !"/".equals(path))
                    || uri.getQuery() != null || uri.getFragment() != null) {
                throw new IllegalArgumentException();
            }
            return normalized;
        } catch (IllegalArgumentException exception) {
            throw new AppException("CONSENT_PUBLIC_URL_INVALID",
                    "Consent public URL must be an absolute HTTP(S) origin", HttpStatus.BAD_REQUEST);
        }
    }
}
