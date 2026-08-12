package com.ventourkids.features.media.service;

import com.ventourkids.features.media.dto.InsightFaceEmbeddingResponse;
import com.ventourkids.features.media.dto.InsightFaceRecognitionResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

@Service
public class HttpInsightFaceClient implements InsightFaceClient {
    private static final Logger log = LoggerFactory.getLogger(HttpInsightFaceClient.class);

    private final RestClient restClient;
    private final boolean enabled;
    private final List<String> baseUrls;
    private final String apiKey;

    public HttpInsightFaceClient(
            RestClient.Builder restClientBuilder,
            @Value("${media.insightface.enabled:true}") boolean enabled,
            @Value("${media.insightface.base-url:}") String baseUrl,
            @Value("${media.insightface.docker-base-url:http://insightface:8088}") String dockerBaseUrl,
            @Value("${media.insightface.fallback-base-urls:}") String fallbackBaseUrls,
            @Value("${media.insightface.api-key:}") String apiKey) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(3_000);
        requestFactory.setReadTimeout(60_000);
        this.restClient = restClientBuilder.requestFactory(requestFactory).build();
        this.enabled = enabled;
        this.baseUrls = resolveBaseUrls(baseUrl, dockerBaseUrl, fallbackBaseUrls);
        this.apiKey = apiKey;
    }

    @Override
    public InsightFaceEmbeddingResponse embed(byte[] imageBytes, String filename) {
        if (!enabled || baseUrls.isEmpty()) {
            return new InsightFaceEmbeddingResponse(List.of());
        }

        return callInsightFace(
                "embed",
                "InsightFace không xử lý được ảnh khuôn mặt",
                baseUrl -> {
                    var body = new LinkedMultiValueMap<String, Object>();
                    body.add("image", imageResource(imageBytes, filename));
                    InsightFaceEmbeddingResponse response = restClient.post()
                            .uri(baseUrl + "/embed")
                            .contentType(MediaType.MULTIPART_FORM_DATA)
                            .headers(headers -> addApiKey(headers))
                            .body(body)
                            .retrieve()
                            .body(InsightFaceEmbeddingResponse.class);
                    return response == null ? new InsightFaceEmbeddingResponse(List.of()) : response;
                });
    }

    @Override
    public InsightFaceRecognitionResponse recognize(byte[] imageBytes, String filename, UUID tourId, UUID groupId) {
        if (!enabled || baseUrls.isEmpty()) {
            return new InsightFaceRecognitionResponse(List.of());
        }

        return callInsightFace(
                "recognize",
                "InsightFace không nhận diện được khuôn mặt trong media",
                baseUrl -> {
                    var body = new LinkedMultiValueMap<String, Object>();
                    body.add("tourId", tourId.toString());
                    if (groupId != null) {
                        body.add("groupId", groupId.toString());
                    }
                    body.add("image", imageResource(imageBytes, filename));
                    InsightFaceRecognitionResponse response = restClient.post()
                            .uri(baseUrl + "/recognize")
                            .contentType(MediaType.MULTIPART_FORM_DATA)
                            .headers(headers -> addApiKey(headers))
                            .body(body)
                            .retrieve()
                            .body(InsightFaceRecognitionResponse.class);
                    return response == null ? new InsightFaceRecognitionResponse(List.of()) : response;
                });
    }

    private <T> T callInsightFace(String operation, String unavailableMessage, Function<String, T> request) {
        RestClientException lastException = null;

        for (int index = 0; index < baseUrls.size(); index++) {
            String candidateBaseUrl = baseUrls.get(index);
            boolean hasNext = index + 1 < baseUrls.size();
            try {
                return request.apply(candidateBaseUrl);
            } catch (RestClientResponseException exception) {
                lastException = exception;
                if (!hasNext || !shouldRetryHttpStatus(exception)) {
                    throw new InsightFaceUnavailableException(
                            unavailableMessage
                                    + ": HTTP "
                                    + exception.getStatusCode()
                                    + " từ "
                                    + candidateBaseUrl
                                    + " "
                                    + compactBody(exception.getResponseBodyAsString()),
                            exception);
                }
                log.warn(
                        "InsightFace {} failed at {} with HTTP {}; trying next endpoint",
                        operation,
                        candidateBaseUrl,
                        exception.getStatusCode());
            } catch (RestClientException exception) {
                lastException = exception;
                if (!hasNext) {
                    break;
                }
                log.warn(
                        "InsightFace {} failed at {}; trying next endpoint: {}",
                        operation,
                        candidateBaseUrl,
                        exception.getMessage());
            }
        }

        throw new InsightFaceUnavailableException(
                unavailableMessage + ". Đã thử các endpoint: " + String.join(", ", baseUrls),
                lastException);
    }

    private boolean shouldRetryHttpStatus(RestClientResponseException exception) {
        int statusCode = exception.getStatusCode().value();
        return statusCode == 404 || exception.getStatusCode().is5xxServerError();
    }

    static List<String> resolveBaseUrls(String baseUrl, String dockerBaseUrl, String fallbackBaseUrls) {
        Set<String> urls = new LinkedHashSet<>();
        addUrl(urls, baseUrl);
        addUrl(urls, dockerBaseUrl);
        if (StringUtils.hasText(fallbackBaseUrls)) {
            for (String fallbackBaseUrl : fallbackBaseUrls.split(",")) {
                addUrl(urls, fallbackBaseUrl);
            }
        }
        return new ArrayList<>(urls);
    }

    private static void addUrl(Set<String> urls, String value) {
        if (!StringUtils.hasText(value)) {
            return;
        }
        String normalized = value.trim();
        while (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        if (StringUtils.hasText(normalized)) {
            urls.add(normalized);
        }
    }

    private void addApiKey(HttpHeaders headers) {
        if (StringUtils.hasText(apiKey)) {
            headers.setBearerAuth(apiKey);
        }
    }

    private ByteArrayResource imageResource(byte[] imageBytes, String filename) {
        return new ByteArrayResource(imageBytes) {
            @Override
            public String getFilename() {
                return StringUtils.hasText(filename) ? filename : "media.jpg";
            }
        };
    }

    private String compactBody(String body) {
        if (!StringUtils.hasText(body)) {
            return "";
        }
        String compact = body.replaceAll("\\s+", " ").trim();
        return compact.length() > 240 ? compact.substring(0, 240) + "..." : compact;
    }
}
