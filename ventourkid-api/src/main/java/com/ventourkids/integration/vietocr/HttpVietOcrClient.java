package com.ventourkids.integration.vietocr;

import com.ventourkids.features.booking.config.ContractOcrProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

@Service
public class HttpVietOcrClient implements VietOcrClient {
    private static final Logger log = LoggerFactory.getLogger(HttpVietOcrClient.class);

    private final RestClient restClient;
    private final List<String> baseUrls;
    private final String apiKey;

    public HttpVietOcrClient(
            RestClient.Builder restClientBuilder,
            ContractOcrProperties properties) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(3_000);
        requestFactory.setReadTimeout(Math.max(properties.timeoutSeconds(), 1) * 1_000);
        this.restClient = restClientBuilder.requestFactory(requestFactory).build();
        this.baseUrls = resolveBaseUrls(
                properties.baseUrl(),
                properties.dockerBaseUrl(),
                properties.fallbackBaseUrls());
        this.apiKey = properties.apiKey();
    }

    @Override
    public VietOcrExtractAmountsResponse extractAmounts(
            String pdfText,
            List<byte[]> pagePngBytes,
            BigDecimal proposalTotal,
            BigDecimal proposalDeposit) {
        if (baseUrls.isEmpty()) {
            throw new VietOcrUnavailableException("VietOCR base URL is not configured", null);
        }

        return callVietOcr(baseUrl -> {
            var body = new LinkedMultiValueMap<String, Object>();
            if (StringUtils.hasText(pdfText)) {
                body.add("text", pdfText);
            }
            if (proposalTotal != null) {
                body.add("proposalTotal", proposalTotal.toPlainString());
            }
            if (proposalDeposit != null) {
                body.add("proposalDeposit", proposalDeposit.toPlainString());
            }
            if (pagePngBytes != null) {
                for (int index = 0; index < pagePngBytes.size(); index++) {
                    byte[] pageBytes = pagePngBytes.get(index);
                    body.add("pages", pngResource(pageBytes, "page-" + (index + 1) + ".png"));
                }
            }

            VietOcrExtractAmountsResponse response = restClient.post()
                    .uri(baseUrl + "/extract-amounts")
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .headers(this::addApiKey)
                    .body(body)
                    .retrieve()
                    .body(VietOcrExtractAmountsResponse.class);
            if (response == null) {
                throw new VietOcrUnavailableException("VietOCR returned an empty response", null);
            }
            return response;
        });
    }

    private <T> T callVietOcr(Function<String, T> request) {
        RestClientException lastException = null;

        for (int index = 0; index < baseUrls.size(); index++) {
            String candidateBaseUrl = baseUrls.get(index);
            boolean hasNext = index + 1 < baseUrls.size();
            try {
                return request.apply(candidateBaseUrl);
            } catch (RestClientResponseException exception) {
                lastException = exception;
                if (!hasNext || !shouldRetryHttpStatus(exception)) {
                    throw new VietOcrUnavailableException(
                            "VietOCR không quét được hợp đồng: HTTP "
                                    + exception.getStatusCode()
                                    + " từ "
                                    + candidateBaseUrl,
                            exception);
                }
                log.warn(
                        "VietOCR failed at {} with HTTP {}; trying next endpoint",
                        candidateBaseUrl,
                        exception.getStatusCode());
            } catch (RestClientException exception) {
                lastException = exception;
                if (!hasNext) {
                    break;
                }
                log.warn(
                        "VietOCR failed at {}; trying next endpoint: {}",
                        candidateBaseUrl,
                        exception.getMessage());
            }
        }

        throw new VietOcrUnavailableException(
                "VietOCR không khả dụng. Đã thử: " + String.join(", ", baseUrls),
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

    private ByteArrayResource pngResource(byte[] imageBytes, String filename) {
        return new ByteArrayResource(imageBytes) {
            @Override
            public String getFilename() {
                return filename;
            }
        };
    }
}
