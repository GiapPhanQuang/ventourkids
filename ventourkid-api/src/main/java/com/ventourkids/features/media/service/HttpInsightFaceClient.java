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
            @Value("${media.insightface.enabled:true}") boolean enabled,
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
        // [FACE-DEBUG] TẠM THỜI — gỡ sau khi debug xong
        System.out.println("[FACE-DEBUG] embed() called | enabled=" + enabled
                + " | baseUrl=" + baseUrl
                + " | filename=" + filename
                + " | imageBytes=" + (imageBytes == null ? 0 : imageBytes.length));
        if (!enabled || !StringUtils.hasText(baseUrl)) {
            System.out.println("[FACE-DEBUG] embed() SHORT-CIRCUIT (enabled=" + enabled
                    + ", baseUrl blank=" + !StringUtils.hasText(baseUrl) + ") -> KHÔNG gọi HTTP, trả rỗng");
            return new InsightFaceEmbeddingResponse(List.of());
        }

        var body = new LinkedMultiValueMap<String, Object>();
        body.add("image", imageResource(imageBytes, filename));

        String uri = baseUrl + "/embed";
        System.out.println("[FACE-DEBUG] embed() -> POST " + uri
                + " | contentType=multipart/form-data | part 'image'=" + (imageBytes == null ? 0 : imageBytes.length) + " bytes"
                + " | apiKey=" + (StringUtils.hasText(apiKey) ? "(set)" : "(none)"));
        long t0 = System.currentTimeMillis();
        try {
            InsightFaceEmbeddingResponse response = restClient.post()
                    .uri(uri)
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .headers(headers -> addApiKey(headers))
                    .body(body)
                    .retrieve()
                    .body(InsightFaceEmbeddingResponse.class);
            int faces = response == null ? 0 : response.safeFaces().size();
            System.out.println("[FACE-DEBUG] embed() OK sau " + (System.currentTimeMillis() - t0) + "ms"
                    + " | insightface trả về faces=" + faces
                    + " | response=" + (response == null ? "null" : "có body"));
            return response == null ? new InsightFaceEmbeddingResponse(List.of()) : response;
        } catch (RestClientResponseException exception) {
            System.out.println("[FACE-DEBUG] embed() insightface trả HTTP LỖI " + exception.getStatusCode()
                    + " sau " + (System.currentTimeMillis() - t0) + "ms"
                    + " | body=" + compactBody(exception.getResponseBodyAsString()));
            throw new InsightFaceUnavailableException(
                    "InsightFace không xử lý được ảnh khuôn mặt: HTTP "
                            + exception.getStatusCode()
                            + " "
                            + compactBody(exception.getResponseBodyAsString()),
                    exception);
        } catch (RestClientException exception) {
            // Đây là lỗi KẾT NỐI (không tới được insightface): ConnectException / UnknownHostException / timeout...
            Throwable cause = exception.getCause();
            System.out.println("[FACE-DEBUG] embed() KHÔNG KẾT NỐI ĐƯỢC insightface sau " + (System.currentTimeMillis() - t0) + "ms"
                    + " | url=" + uri
                    + " | exception=" + exception.getClass().getName() + ": " + exception.getMessage()
                    + " | cause=" + (cause == null ? "-" : cause.getClass().getName() + ": " + cause.getMessage()));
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
