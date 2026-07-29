package com.ventourkids.security.jwt;

import com.ventourkids.features.identity.repository.AccountPermissionRepository;
import com.ventourkids.features.identity.repository.AccountRoleAssignmentRepository;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * JWT authentication filter. Roles/permissions for authorization are loaded live from
 * {@code roles.permissions} jsonb (via account_roles), so admin UI permission edits apply on the
 * next request without waiting for token re-issue. JWT still authenticates identity/session.
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {
    private final JwtTokenProvider jwtTokenProvider;
    private final JwtBlacklistService jwtBlacklistService;
    private final AccountPermissionRepository accountPermissionRepository;
    private final AccountRoleAssignmentRepository accountRoleAssignmentRepository;

    public JwtAuthenticationFilter(
            JwtTokenProvider jwtTokenProvider,
            JwtBlacklistService jwtBlacklistService,
            AccountPermissionRepository accountPermissionRepository,
            AccountRoleAssignmentRepository accountRoleAssignmentRepository) {
        this.jwtTokenProvider = jwtTokenProvider;
        this.jwtBlacklistService = jwtBlacklistService;
        this.accountPermissionRepository = accountPermissionRepository;
        this.accountRoleAssignmentRepository = accountRoleAssignmentRepository;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String token = resolveBearerToken(request);
        if (token != null && SecurityContextHolder.getContext().getAuthentication() == null) {
            try {
                Claims claims = jwtTokenProvider.parse(token);
                if ("INVITE_SET_PASSWORD".equals(claims.get("typ", String.class))) {
                    SecurityContextHolder.clearContext();
                } else if (!jwtBlacklistService.isBlacklisted(claims.getId())) {
                    UUID accountId = UUID.fromString(claims.getSubject());
                    List<SimpleGrantedAuthority> authorities = buildLiveAuthorities(accountId, claims);
                    UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                            claims.getSubject(),
                            null,
                            authorities);
                    SecurityContextHolder.getContext().setAuthentication(authentication);
                }
            } catch (RuntimeException ignored) {
                SecurityContextHolder.clearContext();
            }
        }
        filterChain.doFilter(request, response);
    }

    /**
     * Prefer DB jsonb grants; fall back to JWT claims if DB lookup fails (e.g. transient).
     */
    private List<SimpleGrantedAuthority> buildLiveAuthorities(UUID accountId, Claims claims) {
        List<SimpleGrantedAuthority> authorities = new ArrayList<>();
        try {
            for (String role : accountRoleAssignmentRepository.findRoleCodesByAccountId(accountId)) {
                if (StringUtils.hasText(role)) {
                    authorities.add(new SimpleGrantedAuthority("ROLE_" + role));
                }
            }
            for (String permission : accountPermissionRepository.findPermissionCodesByAccountId(accountId)) {
                if (StringUtils.hasText(permission)) {
                    authorities.add(new SimpleGrantedAuthority(permission));
                }
            }
            if (!authorities.isEmpty()) {
                mergeClaimAuthorities(authorities, claims);
                return authorities;
            }
        } catch (RuntimeException ignored) {
            // fall through to JWT claims
        }
        return authoritiesFromClaims(claims);
    }

    /**
     * Union JWT roles/permissions when DB returned roles but no permission codes yet
     * (e.g. stale role row before bootstrap merge, or token issued before grant sync).
     */
    private void mergeClaimAuthorities(List<SimpleGrantedAuthority> authorities, Claims claims) {
        Set<String> existing = authorities.stream()
                .map(SimpleGrantedAuthority::getAuthority)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        boolean hasPermissionGrant = existing.stream().anyMatch(auth -> !auth.startsWith("ROLE_"));
        if (hasPermissionGrant) {
            return;
        }
        for (SimpleGrantedAuthority claimAuthority : authoritiesFromClaims(claims)) {
            if (existing.add(claimAuthority.getAuthority())) {
                authorities.add(claimAuthority);
            }
        }
    }

    private List<SimpleGrantedAuthority> authoritiesFromClaims(Claims claims) {
        List<SimpleGrantedAuthority> authorities = new ArrayList<>();
        addRoleAuthorities(claims.get("roles"), authorities);
        List<?> permissions = claims.get("permissions", List.class);
        if (permissions != null) {
            permissions.stream()
                    .map(String::valueOf)
                    .filter(StringUtils::hasText)
                    .map(SimpleGrantedAuthority::new)
                    .forEach(authorities::add);
        }
        return authorities;
    }

    private Set<String> addRoleAuthorities(Object rolesClaim, List<SimpleGrantedAuthority> authorities) {
        Set<String> roles = new LinkedHashSet<>();
        if (rolesClaim instanceof List<?> roleClaims) {
            roleClaims.stream()
                    .map(String::valueOf)
                    .filter(StringUtils::hasText)
                    .forEach(role -> {
                        authorities.add(new SimpleGrantedAuthority("ROLE_" + role));
                        roles.add(role);
                    });
            return roles;
        }

        String role = String.valueOf(rolesClaim);
        if (StringUtils.hasText(role) && !"null".equals(role)) {
            authorities.add(new SimpleGrantedAuthority("ROLE_" + role));
            roles.add(role);
        }
        return roles;
    }

    private String resolveBearerToken(HttpServletRequest request) {
        String authorization = request.getHeader("Authorization");
        if (StringUtils.hasText(authorization) && authorization.startsWith("Bearer ")) {
            return authorization.substring(7);
        }

        if (request.getCookies() != null) {
            for (Cookie cookie : request.getCookies()) {
                if ("accessToken".equals(cookie.getName())) {
                    return cookie.getValue();
                }
            }
        }
        return null;
    }
}
