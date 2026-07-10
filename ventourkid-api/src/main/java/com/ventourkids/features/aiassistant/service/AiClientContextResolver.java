package com.ventourkids.features.aiassistant.service;



import com.ventourkids.features.aiassistant.entity.AiConversation;

import com.ventourkids.features.aiassistant.model.AiChatAudience;

import com.ventourkids.features.aiassistant.model.AiQueryClientContext;

import com.ventourkids.features.identity.repository.AccountRoleAssignmentRepository;

import jakarta.servlet.http.HttpServletRequest;

import lombok.RequiredArgsConstructor;

import org.springframework.security.authentication.AnonymousAuthenticationToken;

import org.springframework.security.core.Authentication;

import org.springframework.security.core.authority.SimpleGrantedAuthority;

import org.springframework.security.core.context.SecurityContextHolder;

import org.springframework.stereotype.Component;

import org.springframework.util.StringUtils;



import java.util.List;

import java.util.UUID;



@Component

@RequiredArgsConstructor

public class AiClientContextResolver {

    private final AiChatRoleService chatRoleService;

    private final AccountRoleAssignmentRepository accountRoleAssignmentRepository;



    public AiQueryClientContext resolve(HttpServletRequest request) {

        UUID accountId = resolveAccountIdFromSecurityContext();

        String clientIp = resolveClientIp(request);

        if (accountId == null) {

            return AiQueryClientContext.anonymous(clientIp);

        }

        return resolveForAccount(accountId, clientIp);

    }

    public AiQueryClientContext enrichFromSessionHint(AiQueryClientContext context, String sessionId) {
        if (context != null && context.accountId() != null) {
            return context;
        }
        MatcherSessionAccount sessionAccount = parseAccountSessionId(sessionId);
        if (sessionAccount.accountId() == null) {
            return context != null ? context : AiQueryClientContext.anonymous("unknown");
        }
        String clientIp = context != null && StringUtils.hasText(context.clientIp())
                ? context.clientIp()
                : "unknown";
        return resolveForAccount(sessionAccount.accountId(), clientIp);
    }

    public AiQueryClientContext enrichFromConversation(AiQueryClientContext context, AiConversation conversation) {

        String clientIp = context != null && StringUtils.hasText(context.clientIp())

                ? context.clientIp()

                : "unknown";

        UUID accountId = context != null ? context.accountId() : null;

        if (accountId == null && conversation != null) {

            accountId = conversation.getAccountId();

        }

        if (accountId == null) {

            MatcherSessionAccount sessionAccount = parseAccountSessionId(

                    conversation != null ? conversation.getSessionId() : null

            );

            accountId = sessionAccount.accountId();

        }

        if (accountId == null) {

            return context != null ? context : AiQueryClientContext.anonymous(clientIp);

        }

        return resolveForAccount(accountId, clientIp);

    }



    private AiQueryClientContext resolveForAccount(UUID accountId, String clientIp) {

        String roleCode = resolveRoleCodeFromDatabase(accountId);

        if (!StringUtils.hasText(roleCode)) {

            roleCode = chatRoleService.resolvePrimaryRoleCode();

        }

        AiChatAudience audience = chatRoleService.resolveAudience(roleCode, true);

        return new AiQueryClientContext(clientIp, accountId, audience, roleCode);

    }



    private String resolveRoleCodeFromDatabase(UUID accountId) {

        List<String> roleCodes = accountRoleAssignmentRepository.findRoleCodesByAccountId(accountId);

        if (roleCodes.isEmpty()) {

            return null;

        }

        return chatRoleService.resolvePrimaryRoleCode(

                roleCodes.stream()

                        .map(code -> new SimpleGrantedAuthority("ROLE_" + code))

                        .toList()

        );

    }



    private UUID resolveAccountIdFromSecurityContext() {

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null

                || !authentication.isAuthenticated()

                || authentication instanceof AnonymousAuthenticationToken) {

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



    private MatcherSessionAccount parseAccountSessionId(String sessionId) {

        if (!StringUtils.hasText(sessionId) || !sessionId.startsWith("a-")) {

            return new MatcherSessionAccount(null);

        }

        String remainder = sessionId.substring(2);

        int suffixIndex = remainder.indexOf("-x-");

        String uuidPart = suffixIndex >= 0 ? remainder.substring(0, suffixIndex) : remainder;

        try {

            return new MatcherSessionAccount(UUID.fromString(uuidPart));

        } catch (IllegalArgumentException ignored) {

            return new MatcherSessionAccount(null);

        }

    }



    private String resolveClientIp(HttpServletRequest request) {

        String forwardedFor = request.getHeader("X-Forwarded-For");

        if (forwardedFor != null && !forwardedFor.isBlank()) {

            return forwardedFor.split(",")[0].trim();

        }

        return request.getRemoteAddr();

    }



    private record MatcherSessionAccount(UUID accountId) {

    }

}


