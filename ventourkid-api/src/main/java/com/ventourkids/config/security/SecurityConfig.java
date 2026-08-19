package com.ventourkids.config.security;

import com.ventourkids.security.AccountStatusFilter;
import com.ventourkids.security.jwt.JwtAuthenticationFilter;
import com.ventourkids.security.permission.AccountPermission;
import jakarta.servlet.DispatcherType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import java.util.Arrays;
import java.util.List;

/**
 * Security configuration for the application.
 */
@Configuration
@EnableWebSecurity
@org.springframework.context.annotation.Import(com.ventourkids.common.exception.CustomErrorResponseWriter.class)
@EnableMethodSecurity
public class SecurityConfig {
        /**
         * Creates a security filter chain with the specified HTTP security and JWT
         * authentication filter.
         *
         * @param http                    the HTTP security instance
         * @param jwtAuthenticationFilter the JWT authentication filter
         * @return the security filter chain
         * @throws Exception if an error occurs while configuring the security filter
         *                   chain
         */
        @Bean
        public SecurityFilterChain securityFilterChain(HttpSecurity http,
                        JwtAuthenticationFilter jwtAuthenticationFilter,
                        AccountStatusFilter accountStatusFilter,
                        CustomAuthenticationEntryPoint authenticationEntryPoint,
                        CustomAccessDeniedHandler accessDeniedHandler)
                        throws Exception {
                return http
                                .csrf(AbstractHttpConfigurer::disable)
                                .cors(Customizer.withDefaults())
                                .sessionManagement(session -> session
                                                .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                                .exceptionHandling(exceptions -> exceptions
                                                .authenticationEntryPoint(authenticationEntryPoint)
                                                .accessDeniedHandler(accessDeniedHandler))
                                .authorizeHttpRequests(auth -> auth
                                                // SSE/async dispatch re-enters the filter chain without JWT filter;
                                                // initial REQUEST was already authenticated.
                                                .dispatcherTypeMatchers(DispatcherType.ASYNC, DispatcherType.ERROR)
                                                .permitAll()
                                                .requestMatchers(
                                                                "/swagger-ui.html",
                                                                "/swagger-ui/**",
                                                                "/v3/api-docs",
                                                                "/v3/api-docs/**")
                                                .permitAll()
                                                .requestMatchers(HttpMethod.POST,
                                                                "/api/v1/auth/register/otp/send",
                                                                "/api/v1/auth/register",
                                                                "/api/v1/auth/password-reset/otp/send",
                                                                "/api/v1/auth/password-reset",
                                                                "/api/v1/auth/login",
                                                                "/api/v1/auth/google-login",
                                                                "/api/v1/auth/refresh",
                                                                "/api/v1/auth/logout",
                                                                "/api/v1/auth/school-representative-requests",
                                                                "/api/v1/auth/school-representative-requests/email-verification",
                                                                // Invitation activation — public; auth is via challenge JWT claim, not Bearer
                                                                "/api/v1/auth/invitations/accept",
                                                                "/api/v1/auth/invitations/set-password",
                                                                "/api/v1/ai/query",
                                                                "/api/v1/ai/conversations",
                                                                "/api/v1/ai/messages/stream")
                                                .permitAll()
                                                .requestMatchers(HttpMethod.GET, "/api/v1/ai/config", "/api/v1/ai/conversations/**")
                                                .permitAll()
                                                .requestMatchers(HttpMethod.GET,
                                                                "/api/v1/auth/school-representative-requests/*/status",
                                                                "/api/v1/auth/school-representative-requests/place/autocomplete",
                                                                "/api/v1/auth/school-representative-requests/place/details",
                                                                "/api/v1/auth/schools/search")
                                                .permitAll()
                                                // BR-69: public-facing tour package browsing must not
                                                // require authentication (ADR-09, UC-PUB-02/03/04).
                                                .requestMatchers(HttpMethod.GET, "/api/v1/public/**")
                                                .permitAll()
                                                .requestMatchers(HttpMethod.POST, "/api/v1/public/consents/**")
                                                .permitAll()
                                                .requestMatchers(HttpMethod.POST, "/api/v1/webhooks/livekit")
                                                .permitAll()
                                                .requestMatchers("/api/v1/admin/accounts/**")
                                                .hasAuthority(AccountPermission.ACCOUNT_MANAGE.authority())
                                                .requestMatchers("/api/v1/admin/dashboard")
                                                .hasAuthority("DASHBOARD_ADMIN_VIEW")
                                                .requestMatchers("/api/v1/admin/roles/**", "/api/v1/admin/permissions/**")
                                                .hasAuthority("ROLE_MANAGE")
                                                .requestMatchers("/api/v1/admin/audit-logs/**")
                                                .hasAuthority("AUDIT_LOG_VIEW")
                                                .requestMatchers("/api/v1/admin/system-policies/**")
                                                .hasAuthority("SYSTEM_POLICY_MANAGE")
                                                .requestMatchers("/api/v1/admin/contact-site/**")
                                                .hasAuthority("SYSTEM_POLICY_MANAGE")
                                                .requestMatchers("/api/v1/admin/ai-chatbot/**")
                                                .hasAuthority("AI_CHATBOT_MANAGE")
                                                .requestMatchers("/api/v1/admin/retention-policies/**")
                                                .hasAuthority("DATA_RETENTION_MANAGE")
                                                .requestMatchers("/api/v1/admin/dev/**")
                                                .hasAuthority("DATA_RETENTION_MANAGE")
                                                .requestMatchers("/api/v1/admin/sessions/**")
                                                .hasAuthority("SESSION_MANAGE")
                                                .requestMatchers("/api/v1/admin/schools/**")
                                                .hasAuthority("SCHOOL_MANAGE")
                                                .requestMatchers(HttpMethod.GET, "/api/v1/me/profile")
                                                .hasAuthority(AccountPermission.PROFILE_READ.authority())
                                                .requestMatchers(HttpMethod.PATCH, "/api/v1/me/profile")
                                                .hasAuthority(AccountPermission.PROFILE_UPDATE.authority())
                                                .requestMatchers(HttpMethod.POST,
                                                                "/api/v1/privacy/anonymization-requests/*/approve")
                                                .hasAuthority(AccountPermission.DATA_ANONYMIZATION_APPROVE.authority())
                                                .requestMatchers(HttpMethod.POST,
                                                                "/api/v1/privacy/anonymization-requests")
                                                .hasAuthority(AccountPermission.DATA_ANONYMIZATION_REQUEST.authority())
                                                // Device auth is HMAC signature, not JWT.
                                                .requestMatchers(HttpMethod.POST,
                                                                "/api/v1/tracking/device-telemetry",
                                                                "/api/v1/tracking/telemetry",
                                                                "/api/v1/tracking/telemetry/batch")
                                                .permitAll()
                                                // EventSource cannot set Authorization; ticket is the authz.
                                                .requestMatchers(HttpMethod.GET, "/api/v1/tracking/stream")
                                                .permitAll()
                                                .requestMatchers(HttpMethod.GET, "/api/v1/tracking/raw-telemetry")
                                                .hasAnyAuthority("TRACKING_VIEW", "TRACKING_ALERT_MANAGE")
                                                .requestMatchers(HttpMethod.POST,
                                                                "/api/v1/tracking/devices",
                                                                "/api/v1/tracking/devices/register")
                                                .hasAuthority("GPS_DEVICE_MANAGE")
                                                .requestMatchers(HttpMethod.POST,
                                                                "/api/v1/tracking/assignments/*/replace-device",
                                                                "/api/v1/tracking/assignments/*/replacement-preview",
                                                                "/api/v1/tracking/assignments/replace")
                                                .hasAuthority("TRACKING_REPLACE")
                                                .requestMatchers(HttpMethod.POST, "/api/v1/tracking/assignments")
                                                .hasAuthority("TRACKING_ASSIGN")
                                                .requestMatchers(HttpMethod.POST, "/api/v1/tracking/assignments/backup-custody")
                                                .hasAuthority("TRACKING_ASSIGN")
                                                .requestMatchers(HttpMethod.GET, "/api/v1/tracking/assignments/available-backup-devices")
                                                .hasAuthority("TRACKING_ASSIGN")
                                                .requestMatchers(HttpMethod.PATCH, "/api/v1/tracking/devices/*/credential")
                                                .hasAuthority("GPS_DEVICE_MANAGE")
                                                .requestMatchers(HttpMethod.POST,
                                                                "/api/v1/tracking/devices/*/broker-sync/retry",
                                                                "/api/v1/tracking/devices/*/revoke")
                                                .hasAuthority("GPS_DEVICE_MANAGE")
                                                .requestMatchers(HttpMethod.GET,
                                                                "/api/v1/tracking/devices",
                                                                "/api/v1/tracking/devices/**")
                                                .hasAuthority("GPS_DEVICE_MANAGE")
                                                .requestMatchers(HttpMethod.POST, "/api/v1/tracking/realtime-tickets")
                                                .authenticated()
                                                .requestMatchers("/api/v1/tracking/**").authenticated()
                                                .requestMatchers(HttpMethod.POST,
                                                                "/api/v1/livestreams/start",
                                                                "/api/v1/livestreams/*/stop")
                                                .hasAuthority("LIVESTREAM_MANAGE")
                                                .requestMatchers("/api/v1/livestreams/**")
                                                .hasAuthority("LIVESTREAM_VIEW")
                                                .requestMatchers("/api/v1/parent/livestreams/**")
                                                .hasAuthority("LIVESTREAM_VIEW")
                                                // Actuator endpoints — accessible by Prometheus (no auth)
                                                .requestMatchers("/actuator/health", "/actuator/prometheus", "/actuator/info")
                                                .permitAll()
                                                .anyRequest().authenticated())
                                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                                .addFilterAfter(accountStatusFilter, JwtAuthenticationFilter.class)
                                .build();
        }

        /**
         * Creates a CORS configuration source with the specified allowed origins.
         *
         * @param allowedOrigins the allowed origins
         * @return the CORS configuration source
         */
        @Bean
        public CorsConfigurationSource corsConfigurationSource(
                        @Value("${app.cors.allowed-origins:http://localhost:5173}") String allowedOrigins,
                        @Value("${app.cors.allowed-origin-patterns:http://localhost:*,http://127.0.0.1:*,http://10.0.2.2:*,http://192.168.*:*}") String allowedOriginPatterns) {
                CorsConfiguration configuration = new CorsConfiguration();
                configuration.setAllowedOrigins(Arrays.stream(allowedOrigins.split(","))
                                .map(String::trim)
                                .filter(origin -> !origin.isEmpty())
                                .toList());
                configuration.setAllowedOriginPatterns(Arrays.stream(allowedOriginPatterns.split(","))
                                .map(String::trim)
                                .filter(origin -> !origin.isEmpty())
                                .toList());
                configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
                configuration.setAllowedHeaders(List.of(
                                "Authorization",
                                "Content-Type",
                                "Accept",
                                "Accept-Language",
                                "Origin",
                                "X-Requested-With",
                                "Last-Event-ID",
                                "X-Audit-Reason",
                                "X-Tracking-Audit-Reason",
                                "X-Request-ID",
                                "Idempotency-Key"));
                configuration.setExposedHeaders(List.of(
                                "Authorization",
                                "Set-Cookie",
                                "X-Request-ID"));
                configuration.setAllowCredentials(true);

                UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
                source.registerCorsConfiguration("/api/**", configuration);
                return source;
        }

        /**
         * Creates a password encoder bean.
         *
         * @return the password encoder
         */
        @Bean
        public PasswordEncoder passwordEncoder() {
                return new BCryptPasswordEncoder();
        }
}
