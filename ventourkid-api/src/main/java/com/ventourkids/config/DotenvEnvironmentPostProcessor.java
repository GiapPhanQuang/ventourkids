package com.ventourkids.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class DotenvEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {
    private static final String PROPERTY_SOURCE_NAME = "ventourkidsDotenv";
    private static final List<Path> CANDIDATE_FILES = List.of(
            Path.of(".env"),
            Path.of("..", ".env"),
            Path.of("..", "..", ".env")
    );
    private static final Map<String, String> SPRING_ALIASES = Map.of(
            "OTP_MAIL_FROM", "email.otp.from",
            "OTP_MAIL_FROM_NAME", "email.otp.from-name",
            "OTP_MAIL_SUBJECT", "email.otp.subject",
            "OTP_MAIL_TEXT_TEMPLATE", "email.otp.text-template",
            "SENDGRID_API_KEY", "email.sendgrid.api-key",
            "SENDGRID_DATA_RESIDENCY", "email.sendgrid.data-residency"
    );

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        Map<String, Object> properties = new LinkedHashMap<>();
        CANDIDATE_FILES.stream()
                .map(path -> path.toAbsolutePath().normalize())
                .filter(Files::isRegularFile)
                .forEach(path -> loadDotenv(path, properties));

        if (properties.isEmpty()) {
            return;
        }

        MutablePropertySources sources = environment.getPropertySources();
        MapPropertySource propertySource = new MapPropertySource(PROPERTY_SOURCE_NAME, properties);
        if (sources.contains(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME)) {
            sources.addAfter(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, propertySource);
        } else if (sources.contains(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME)) {
            sources.addAfter(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME, propertySource);
        } else {
            sources.addFirst(propertySource);
        }
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 5;
    }

    private void loadDotenv(Path path, Map<String, Object> properties) {
        try {
            Map<String, Object> fileProperties = new LinkedHashMap<>();
            Files.readAllLines(path, StandardCharsets.UTF_8).forEach(line -> addProperty(line, fileProperties));
            fileProperties.forEach((key, value) -> putIfUseful(properties, key, value.toString()));
        } catch (IOException ignored) {
            // Optional local configuration should not prevent the app from starting.
        }
    }

    private void addProperty(String line, Map<String, Object> properties) {
        String normalized = line.strip();
        if (normalized.isEmpty() || normalized.startsWith("#")) {
            return;
        }
        if (normalized.startsWith("export ")) {
            normalized = normalized.substring("export ".length()).strip();
        }

        int separator = normalized.indexOf('=');
        if (separator <= 0) {
            return;
        }

        String key = normalized.substring(0, separator).strip();
        String value = stripQuotes(normalized.substring(separator + 1).strip());
        properties.put(key, value);

        String springAlias = SPRING_ALIASES.get(key);
        if (springAlias != null) {
            properties.put(springAlias, value);
        }
    }

    private void putIfUseful(Map<String, Object> properties, String key, String value) {
        Object current = properties.get(key);
        if (current == null || !StringUtils.hasText(current.toString())) {
            properties.put(key, value);
        }
    }

    private String stripQuotes(String value) {
        if (value.length() < 2) {
            return value;
        }
        char first = value.charAt(0);
        char last = value.charAt(value.length() - 1);
        if ((first == '"' && last == '"') || (first == '\'' && last == '\'')) {
            return value.substring(1, value.length() - 1);
        }
        return value;
    }
}
