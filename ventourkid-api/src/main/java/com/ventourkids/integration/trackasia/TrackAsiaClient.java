package com.ventourkids.integration.trackasia;

import com.ventourkids.common.exception.AppException;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;
import java.util.Map;

@Component
public class TrackAsiaClient {

    private final TrackAsiaProperties properties;
    private final RestClient restClient;

    public TrackAsiaClient(TrackAsiaProperties properties, RestClient.Builder restClientBuilder) {
        this.properties = properties;
        this.restClient = restClientBuilder
                .requestFactory(requestFactory(properties.resolvedTimeoutSeconds()))
                .baseUrl(properties.resolvedBaseUrl())
                .build();
    }

    public Map<String, Object> autocomplete(String input, Integer size) {
        ensureConfigured();
        try {
            Map<String, Object> response = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/autocomplete/json")
                            .queryParam("input", input)
                            .queryParam("size", size == null || size <= 0 ? properties.resolvedDefaultSize() : size)
                            .queryParam("new_admin", true)
                            .queryParam("include_old_admin", true)
                            .queryParam("key", properties.apiKey())
                            .build())
                    .retrieve()
                    .body(Map.class);
            return normalizeResponse(response);
        } catch (RestClientResponseException exception) {
            throw mapHttpError(exception);
        } catch (RestClientException exception) {
            throw trackAsiaUnavailable();
        }
    }

    public Map<String, Object> details(String placeId) {
        ensureConfigured();
        try {
            Map<String, Object> response = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/details/json")
                            .queryParam("place_id", placeId)
                            .queryParam("new_admin", true)
                            .queryParam("include_old_admin", true)
                            .queryParam("key", properties.apiKey())
                            .build())
                    .retrieve()
                    .body(Map.class);
            return normalizeResponse(response);
        } catch (RestClientResponseException exception) {
            throw mapHttpError(exception);
        } catch (RestClientException exception) {
            throw trackAsiaUnavailable();
        }
    }

    private void ensureConfigured() {
        if (!StringUtils.hasText(properties.apiKey())) {
            throw new AppException(
                    "TRACKASIA_NOT_CONFIGURED",
                    "TrackAsia API key is not configured",
                    HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    private Map<String, Object> normalizeResponse(Map<String, Object> response) {
        if (response == null) {
            throw trackAsiaUnavailable();
        }
        Object status = response.get("status");
        if (status != null && !"OK".equals(status) && !"ZERO_RESULTS".equals(status)) {
            Object message = response.get("error_message");
            throw new AppException(
                    "TRACKASIA_REQUEST_FAILED",
                    message == null ? "TrackAsia returned an error" : message.toString(),
                    HttpStatus.BAD_GATEWAY);
        }
        return response;
    }

    private AppException trackAsiaUnavailable() {
        return new AppException(
                "TRACKASIA_UNAVAILABLE",
                "Không thể kết nối TrackAsia.",
                HttpStatus.BAD_GATEWAY);
    }

    private AppException mapHttpError(RestClientResponseException exception) {
        HttpStatus status = HttpStatus.resolve(exception.getStatusCode().value());
        if (status == HttpStatus.TOO_MANY_REQUESTS) {
            return new AppException(
                    "TRACKASIA_RATE_LIMITED",
                    "TrackAsia API key đã hết quota hoặc bị rate limit.",
                    HttpStatus.TOO_MANY_REQUESTS);
        }
        if (status == HttpStatus.UNAUTHORIZED || status == HttpStatus.FORBIDDEN) {
            return new AppException(
                    "TRACKASIA_AUTH_FAILED",
                    "TrackAsia API key không hợp lệ hoặc không có quyền truy cập.",
                    HttpStatus.BAD_GATEWAY);
        }
        return new AppException(
                "TRACKASIA_REQUEST_FAILED",
                "TrackAsia trả về lỗi.",
                HttpStatus.BAD_GATEWAY);
    }

    private SimpleClientHttpRequestFactory requestFactory(int timeoutSeconds) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        Duration timeout = Duration.ofSeconds(timeoutSeconds);
        requestFactory.setConnectTimeout(timeout);
        requestFactory.setReadTimeout(timeout);
        return requestFactory;
    }
}
