package com.ventourkids.features.livestream.config;

import io.livekit.server.RoomServiceClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

/**
 * Cấu hình Spring Bean cho LiveKit SDK và HTTP client.
 *
 * <p>Khởi tạo các bean kết nối tới LiveKit Server được triển khai bằng Docker.
 * Các giá trị đọc từ {@code application.yml} → {@code .env}:
 * <ul>
 *   <li>{@code livekit.server-url} — WebSocket URL (vd: {@code ws://localhost:7880})</li>
 *   <li>{@code livekit.api-key}    — API Key khớp với LIVEKIT_KEYS trong docker-compose</li>
 *   <li>{@code livekit.api-secret} — API Secret tương ứng</li>
 * </ul>
 *
 * <p><b>Lưu ý thiết kế:</b> {@code LivestreamService} dùng {@link RestTemplate} để gọi
 * LiveKit Twirp REST API trực tiếp (thay vì Kotlin SDK client) để tránh vấn đề Java interop
 * với {@code VideoGrant} sealed class và Protobuf request types trong SDK v0.6.x.</p>
 *
 * <p>Tham chiếu: {@code KTBMS-MEDIA-IMP-001} ADR-LIV-001</p>
 */
@Configuration
public class LiveKitConfig {

    @Value("${livekit.server-url}")
    private String serverUrl;

    @Value("${livekit.api-key}")
    private String apiKey;

    @Value("${livekit.api-secret}")
    private String apiSecret;

    /**
     * Bean {@link RoomServiceClient} — dự phòng cho các use-case nâng cao cần SDK trực tiếp.
     *
     * <p>Hiện tại {@code LivestreamService} dùng {@link RestTemplate} + Twirp API.
     * Bean này giữ lại để phục vụ các tính năng tương lai (vd: list participants, kick user)
     * không cần thiết kế lại config.</p>
     *
     * @return Instance {@link RoomServiceClient} đã được cấu hình với server URL, API key và secret.
     */
    @Bean
    public RoomServiceClient roomServiceClient() {
        String httpUrl = serverUrl.replaceFirst("^ws://", "http://").replaceFirst("^wss://", "https://");
        return RoomServiceClient.createClient(httpUrl, apiKey, apiSecret);
    }

    /**
     * Bean {@link RestTemplate} để gọi LiveKit Twirp REST API.
     *
     * <p>Dùng cho: tạo phòng, xóa phòng, khởi động Egress recording.
     * Pattern endpoint: {@code POST {httpUrl}/twirp/livekit.{Service}/{Method}}
     * với {@code Authorization: Bearer {adminJwt}}.</p>
     *
     * @return Instance {@link RestTemplate} mặc định (không có timeout tùy chỉnh).
     */
    @Bean
    public RestTemplate restTemplate() {
        return new RestTemplate();
    }

    /**
     * Getter cho API Key — dùng trong {@code LivestreamService} khi ký JWT bằng JJWT.
     *
     * @return LiveKit API Key (giá trị từ env {@code LIVEKIT_API_KEY}).
     */
    public String getApiKey() {
        return apiKey;
    }

    /**
     * Getter cho API Secret — dùng để ký Access Token và verify Webhook signature.
     *
     * @return LiveKit API Secret (giá trị từ env {@code LIVEKIT_API_SECRET}).
     */
    public String getApiSecret() {
        return apiSecret;
    }
}
