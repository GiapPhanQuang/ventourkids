package com.ktbms.iam.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ktbms.iam.domain.entity.User;
import com.ktbms.iam.domain.policy.AccountStatusPolicy;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Map;

/**
 * Account status guard filter (ADR-002, BR-14).
 * Runs AFTER JwtAuthFilter. Denies access if account is LOCKED, SUSPENDED,
 * DEACTIVATED, or ANONYMIZED — even with a valid JWT.
 * IAM-TC-008: locked account must receive 403 on protected endpoints.
 */
@Component
@RequiredArgsConstructor
public class AccountStatusFilter extends OncePerRequestFilter {

    private final ObjectMapper objectMapper;

    @Override
    protected void doFilterInternal(
        @NonNull HttpServletRequest request,
        @NonNull HttpServletResponse response,
        @NonNull FilterChain filterChain
    ) throws ServletException, IOException {

        User user = (User) request.getAttribute("_iam_user");

        if (user != null && !AccountStatusPolicy.isAccessAllowed(user.getStatus())) {
            SecurityContextHolder.clearContext();
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            objectMapper.writeValue(response.getWriter(), Map.of(
                "code",    "IAM-014",
                "message", "Account is " + user.getStatus().name().toLowerCase()
                           + ". Access denied.",
                "status",  403
            ));
            return;
        }

        filterChain.doFilter(request, response);
    }
}
