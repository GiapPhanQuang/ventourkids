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

import java.util.List;
import java.util.UUID;

@Service
public class HttpInsightFaceClient implements InsightFaceClient {
    private final RestClient restClient;
    private final boolean enabled;
    private final String baseUrl;
    private final String apiKey;

    public HttpInsightFaceClient(
            RestClient.Builder restClientBuilder,
            @Value("${media.insightface.enabled:false}") boolean enabled,
            @Value("${media.insightface.base-url:}") String baseUrl,
            @Value("${media.insightface.api-key:}") String apiKey) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(10_000);
        requestFactory.setReadTimeout(60_000);
        this.restClient = restClientBuilder.requestFactory(requestFactory).build();
        this.enabled = enabled;
        this.baseUrl = baseUrl;
        this.apiKey = apiKey;
    }

    @Override
    public InsightFaceEmbeddingResponse embed(byte[] imageBytes, String filename) {
        if (!enabled || !StringUtils.hasText(baseUrl)) {
            return new InsightFaceEmbeddingResponse(List.of());
        }

        var body = new LinkedMultiValueMap<String, Object>();
        body.add("image", imageResource(imageBytes, filename));

        try {
            InsightFaceEmbeddingResponse response = restClient.post()
                    .uri(baseUrl + "/embed")
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .headers(headers -> addApiKey(headers))
                    .body(body)
                    .retrieve()
                    .body(InsightFaceEmbeddingResponse.class);
            return response == null ? new InsightFaceEmbeddingResponse(List.of()) : response;
        } catch (RestClientResponseException exception) {
            throw new InsightFaceUnavailableException(
                    "InsightFace không xử lý được ảnh khuôn mặt: HTTP "
                            + exception.getStatusCode()
                            + " "
                            + compactBody(exception.getResponseBodyAsString()),
                    exception);
        } catch (RestClientException exception) {
            throw new InsightFaceUnavailableException("InsightFace không xử lý được ảnh khuôn mặt", exception);
        }
    }

    @Override
    public InsightFaceRecognitionResponse recognize(byte[] imageBytes, String filename, UUID tourId, UUID groupId) {
        if (!enabled || !StringUtils.hasText(baseUrl)) {
            return new InsightFaceRecognitionResponse(List.of());
        }

        var body = new LinkedMultiValueMap<String, Object>();
        body.add("tourId", tourId.toString());
        if (groupId != null) {
            body.add("groupId", groupId.toString());
        }
        body.add("image", imageResource(imageBytes, filename));

        try {
            InsightFaceRecognitionResponse response = restClient.post()
                    .uri(baseUrl + "/recognize")
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .headers(headers -> addApiKey(headers))
                    .body(body)
                    .retrieve()
                    .body(InsightFaceRecognitionResponse.class);
            return response == null ? new InsightFaceRecognitionResponse(List.of()) : response;
        } catch (RestClientResponseException exception) {
            throw new InsightFaceUnavailableException(
                    "InsightFace không nhận diện được khuôn mặt trong media: HTTP "
                            + exception.getStatusCode()
                            + " "
                            + compactBody(exception.getResponseBodyAsString()),
                    exception);
        } catch (RestClientException exception) {
            throw new InsightFaceUnavailableException("InsightFace không nhận diện được khuôn mặt trong media", exception);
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
