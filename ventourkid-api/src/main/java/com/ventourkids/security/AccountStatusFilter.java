package com.ventourkids.security;

import com.ventourkids.common.exception.CustomErrorResponseWriter;
import com.ventourkids.features.identity.entity.AccountStatus;
import com.ventourkids.features.identity.repository.AccountRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

@Component
@org.springframework.context.annotation.Import(com.ventourkids.common.exception.CustomErrorResponseWriter.class)
public class AccountStatusFilter extends OncePerRequestFilter {
    private final AccountRepository accountRepository;
    private final CustomErrorResponseWriter errorResponseWriter;

    public AccountStatusFilter(AccountRepository accountRepository, CustomErrorResponseWriter errorResponseWriter) {
        this.accountRepository = accountRepository;
        this.errorResponseWriter = errorResponseWriter;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return request.getRequestURI().startsWith("/api/v1/auth/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            filterChain.doFilter(request, response);
            return;
        }

        try {
            UUID accountId = UUID.fromString(authentication.getName());
            boolean active = accountRepository.findById(accountId)
                    .map(account -> account.getStatus() == AccountStatus.ACTIVE)
                    .orElse(false);
            if (!active) {
                SecurityContextHolder.clearContext();
                errorResponseWriter.write(response, HttpStatus.FORBIDDEN, "AUTH_ACCOUNT_INACTIVE",
                        "Account is not active");
                return;
            }
        } catch (IllegalArgumentException exception) {
            SecurityContextHolder.clearContext();
            errorResponseWriter.write(response, HttpStatus.UNAUTHORIZED, "AUTH_INVALID_SUBJECT",
                    "Invalid authentication subject");
            return;
        }

        filterChain.doFilter(request, response);
    }
}
