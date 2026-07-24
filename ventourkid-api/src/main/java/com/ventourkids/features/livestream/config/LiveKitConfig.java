package com.ventourkids.features.livestream.config;

import io.livekit.server.EgressServiceClient;
import io.livekit.server.RoomServiceClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * LiveKit Server SDK clients — works with LiveKit Cloud and self-hosted deployments.
 */
@Configuration
public class LiveKitConfig {

    @Value("${livekit.server-url}")
    private String serverUrl;

    @Value("${livekit.api-key}")
    private String apiKey;

    @Value("${livekit.api-secret}")
    private String apiSecret;

    @Bean
    public RoomServiceClient roomServiceClient() {
        return RoomServiceClient.createClient(toHttpUrl(serverUrl), apiKey, apiSecret);
    }

    @Bean
    public EgressServiceClient egressServiceClient() {
        return EgressServiceClient.createClient(toHttpUrl(serverUrl), apiKey, apiSecret);
    }

    public String getApiKey() {
        return apiKey;
    }

    public String getApiSecret() {
        return apiSecret;
    }

    private static String toHttpUrl(String wsUrl) {
        return wsUrl.replaceFirst("^ws://", "http://").replaceFirst("^wss://", "https://");
    }
}
