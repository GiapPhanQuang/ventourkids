package com.ventourkids.integration.sms;

import com.ventourkids.common.exception.AppException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;

@Component
public class GatewaySmsClient implements SmsClient {
    private static final Logger log = LoggerFactory.getLogger(GatewaySmsClient.class);

    private final SmsProperties properties;
    private final RestClient restClient;

    public GatewaySmsClient(SmsProperties properties, RestClient.Builder restClientBuilder) {
        this.properties = properties;
        this.restClient = restClientBuilder
                .requestFactory(requestFactory(properties.gateway().resolvedTimeoutSeconds()))
                .build();
    }

    @Override
    public void sendOtp(String phoneNumber, String otpCode) {
        SmsProperties.Gateway gateway = properties.gateway();
        if (!StringUtils.hasText(gateway.url()) || !StringUtils.hasText(gateway.token())) {
            throw smsFailure("SMS gateway is not configured");
        }

        String url = gateway.url().replaceAll("/+$", "") + "/sms/send";
        String message = buildOtpMessage(otpCode);

        try {
            log.info("Sending OTP SMS via gateway to {}", maskPhone(phoneNumber));
            GatewaySmsResponse response = restClient.post()
                    .uri(url)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + gateway.token())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new GatewaySmsRequest(phoneNumber, message))
                    .retrieve()
                    .body(GatewaySmsResponse.class);

            if (response == null || !response.success()) {
                throw smsFailure("SMS gateway rejected OTP SMS request");
            }
            log.info("OTP SMS gateway accepted request for {}", maskPhone(phoneNumber));
        } catch (RestClientException exception) {
            throw smsFailure("SMS gateway OTP SMS request failed");
        }
    }

    private SimpleClientHttpRequestFactory requestFactory(int timeoutSeconds) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        Duration timeout = Duration.ofSeconds(timeoutSeconds);
        requestFactory.setConnectTimeout(timeout);
        requestFactory.setReadTimeout(timeout);
        return requestFactory;
    }

    private AppException smsFailure(String message) {
        return new AppException("AUTH_OTP_SEND_FAILED", message, HttpStatus.BAD_GATEWAY);
    }

    private String maskPhone(String phoneNumber) {
        if (!StringUtils.hasText(phoneNumber) || phoneNumber.length() < 5) {
            return "***";
        }
        return phoneNumber.substring(0, Math.min(3, phoneNumber.length())) + "***"
                + phoneNumber.substring(phoneNumber.length() - 3);
    }

    private String buildOtpMessage(String otpCode) {
        String template = properties.resolvedOtpTemplate();
        if (template.contains("%s")) {
            return template.formatted(otpCode);
        }
        return template + " " + otpCode;
    }

    private record GatewaySmsRequest(String to, String message) {
    }

    private record GatewaySmsResponse(boolean success, String message) {
    }
}
