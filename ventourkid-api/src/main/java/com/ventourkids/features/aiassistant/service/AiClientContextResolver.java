package com.ventourkids.features.aiassistant.service;

import com.ventourkids.features.aiassistant.model.AiQueryClientContext;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.UUID;

@Component
public class AiClientContextResolver {
    public AiQueryClientContext resolve(HttpServletRequest request) {
        return new AiQueryClientContext(resolveClientIp(request), resolveAccountId());
    }

    private UUID resolveAccountId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return null;
        }
        Object principal = authentication.getPrincipal();
        if (principal instanceof String subject && StringUtils.hasText(subject)) {
            try {
                return UUID.fromString(subject);
            } catch (IllegalArgumentException ignored) {
                return null;
            }
        }
        return null;
    }

    private String resolveClientIp(HttpServletRequest request) {
        String forwardedFor = request.getHeader("X-Forwarded-For");
        if (forwardedFor != null && !forwardedFor.isBlank()) {
            return forwardedFor.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
