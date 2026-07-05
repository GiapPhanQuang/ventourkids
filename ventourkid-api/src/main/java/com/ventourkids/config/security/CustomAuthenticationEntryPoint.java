package com.ventourkids.config.security;

import com.ventourkids.common.exception.CustomErrorResponseWriter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Component
public class CustomAuthenticationEntryPoint implements AuthenticationEntryPoint {
    private final CustomErrorResponseWriter errorResponseWriter;

    public CustomAuthenticationEntryPoint(CustomErrorResponseWriter errorResponseWriter) {
        this.errorResponseWriter = errorResponseWriter;
    }

    @Override
    public void commence(
            HttpServletRequest request,
            HttpServletResponse response,
            AuthenticationException authException) throws IOException {
        errorResponseWriter.write(
                response,
                HttpStatus.UNAUTHORIZED,
                "AUTH_UNAUTHORIZED",
                "Authentication is required");
    }
}
