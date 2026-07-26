package com.ventourkids.security.jwt;

import com.ventourkids.features.identity.catalog.PermissionCatalog;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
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
import jakarta.servlet.http.Cookie;

/**
 * Filter for JWT authentication. This filter intercepts incoming HTTP requests,
 * extracts the JWT token from the Authorization header or cookies, validates
 * it,
 * and sets the authentication in the security context if valid.
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {
    private final JwtTokenProvider jwtTokenProvider;
    private final JwtBlacklistService jwtBlacklistService;

    /**
     * Constructs a new JwtAuthenticationFilter with the specified JWT token
     * provider and blacklist service.
     *
     * @param jwtTokenProvider    the JWT token provider for parsing and validating
     *                            tokens
     * @param jwtBlacklistService the service for checking if a token is blacklisted
     */
    public JwtAuthenticationFilter(JwtTokenProvider jwtTokenProvider, JwtBlacklistService jwtBlacklistService) {
        this.jwtTokenProvider = jwtTokenProvider;
        this.jwtBlacklistService = jwtBlacklistService;
    }

    /**
     * Filters incoming HTTP requests to perform JWT authentication. If a valid
     * JWT token is found in the Authorization header or cookies, the authentication
     * is set in the security context.
     *
     * @param request     the HTTP servlet request
     * @param response    the HTTP servlet response
     * @param filterChain the filter chain to pass the request and response to the
     *                    next filter
     * @throws ServletException if an error occurs during filtering
     * @throws IOException      if an I/O error occurs during filtering
     */
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String token = resolveBearerToken(request);
        if (token != null && SecurityContextHolder.getContext().getAuthentication() == null) {
            try {
                Claims claims = jwtTokenProvider.parse(token);
                if ("INVITE_SET_PASSWORD".equals(claims.get("typ", String.class))) {
                    // Challenge tokens must not authenticate API requests
                    SecurityContextHolder.clearContext();
                } else if (!jwtBlacklistService.isBlacklisted(claims.getId())) {
                    List<SimpleGrantedAuthority> authorities = new ArrayList<>();
                    Set<String> roles = addRoleAuthorities(claims.get("roles"), authorities);
                    List<?> permissions = claims.get("permissions", List.class);
                    if (permissions != null) {
                        permissions.stream()
                                .map(String::valueOf)
                                .map(SimpleGrantedAuthority::new)
                                .forEach(authorities::add);
                    }
                    if (roles.contains("ADMIN")) {
                        addAdminPermissionAuthorities(authorities);
                    }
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

    private void addAdminPermissionAuthorities(List<SimpleGrantedAuthority> authorities) {
        PermissionCatalog.all().stream()
                .map(PermissionCatalog.Entry::code)
                .map(SimpleGrantedAuthority::new)
                .forEach(authorities::add);
    }

    /**
     * Resolves the bearer token from the Authorization header or cookies in the
     * HTTP request. If the Authorization header is present and starts with "Bearer
     * ",
     * the token is extracted from the header. If not, the method checks for a
     * cookie
     * named "accessToken" and returns its value if found.
     *
     * @param request the HTTP servlet request
     * @return the resolved bearer token, or null if not found
     */
    private String resolveBearerToken(HttpServletRequest request) {
        String authorization = request.getHeader("Authorization");
        if (StringUtils.hasText(authorization) && authorization.startsWith("Bearer ")) {
            return authorization.substring(7);
        }

        // Read from cookies if header is missing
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
