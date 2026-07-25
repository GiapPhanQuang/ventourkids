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

/**
 * Implementation of SmsClient that sends OTP SMS messages via an external SMS
 * gateway.
 */
@Component
public class GatewaySmsClient implements SmsClient {
    private static final Logger log = LoggerFactory.getLogger(GatewaySmsClient.class);

    private final SmsProperties properties;
    private final RestClient restClient;

    /**
     * Constructs a new GatewaySmsClient with the specified properties and
     * RestClient builder.
     *
     * @param properties        the SMS properties containing gateway configuration
     * @param restClientBuilder the RestClient builder for making HTTP requests
     */
    public GatewaySmsClient(SmsProperties properties, RestClient.Builder restClientBuilder) {
        this.properties = properties;
        this.restClient = restClientBuilder
                .requestFactory(requestFactory(properties.gateway().resolvedTimeoutSeconds()))
                .build();
    }

    /**
     * Sends an OTP SMS message to the specified phone number.
     *
     * @param phoneNumber the recipient's phone number
     * @param otpCode     the OTP code to be sent
     * @throws AppException if the SMS gateway is not configured or if the request
     *                      fails
     */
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

    /**
     * Sends a free-text SMS message to the specified phone number.
     * The message is sent verbatim — no template processing applied.
     *
     * @param phoneNumber the recipient's phone number
     * @param message     the literal text to send (e.g. invitation deep-link)
     * @throws AppException if the SMS gateway is not configured or if the request
     *                      fails
     */
    @Override
    public void sendText(String phoneNumber, String message) {
        SmsProperties.Gateway gateway = properties.gateway();
        if (!StringUtils.hasText(gateway.url()) || !StringUtils.hasText(gateway.token())) {
            throw smsFailure("SMS gateway is not configured");
        }

        String url = gateway.url().replaceAll("/+$", "") + "/sms/send";

        try {
            log.info("Sending invitation SMS via gateway to {}", maskPhone(phoneNumber));
            GatewaySmsResponse response = restClient.post()
                    .uri(url)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + gateway.token())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new GatewaySmsRequest(phoneNumber, message))
                    .retrieve()
                    .body(GatewaySmsResponse.class);

            if (response == null || !response.success()) {
                throw smsFailure("SMS gateway rejected invitation SMS request");
            }
            log.info("Invitation SMS gateway accepted request for {}", maskPhone(phoneNumber));
        } catch (RestClientException exception) {
            throw smsFailure("SMS gateway invitation SMS request failed");
        }
    }

    /**
     * Creates a SimpleClientHttpRequestFactory with the specified timeout.
     *
     * @param timeoutSeconds the timeout in seconds for the HTTP request
     * @return a configured SimpleClientHttpRequestFactory
     */
    private SimpleClientHttpRequestFactory requestFactory(int timeoutSeconds) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        Duration timeout = Duration.ofSeconds(timeoutSeconds);
        requestFactory.setConnectTimeout(timeout);
        requestFactory.setReadTimeout(timeout);
        return requestFactory;
    }

    /**
     * Creates an AppException for SMS failure with the specified message.
     *
     * @param message the error message
     * @return an AppException indicating SMS failure
     */
    private AppException smsFailure(String message) {
        return new AppException("AUTH_OTP_SEND_FAILED", message, HttpStatus.BAD_GATEWAY);
    }

    /**
     * Masks the phone number for logging purposes, showing only the first 3 and
     * last 3 digits.
     *
     * @param phoneNumber the phone number to be masked
     * @return the masked phone number
     */
    private String maskPhone(String phoneNumber) {
        if (!StringUtils.hasText(phoneNumber) || phoneNumber.length() < 5) {
            return "***";
        }
        return phoneNumber.substring(0, Math.min(3, phoneNumber.length())) + "***"
                + phoneNumber.substring(phoneNumber.length() - 3);
    }

    /**
     * Builds the OTP message using the configured template and the provided OTP
     * code.
     *
     * @param otpCode the OTP code to be included in the message
     * @return the formatted OTP message
     */
    private String buildOtpMessage(String otpCode) {
        String template = properties.resolvedOtpTemplate();
        if (template.contains("%s")) {
            return template.formatted(otpCode);
        }
        return template + " " + otpCode;
    }

    /**
     * Represents the request payload for sending an SMS via the gateway.
     *
     * @param to      the recipient's phone number
     * @param message the message content to be sent
     */
    private record GatewaySmsRequest(String to, String message) {
    }

    /**
     * Represents the response from the SMS gateway after sending an SMS.
     *
     * @param success indicates whether the SMS was sent successfully
     * @param message provides additional information about the result
     */
    private record GatewaySmsResponse(boolean success, String message) {
    }
}
