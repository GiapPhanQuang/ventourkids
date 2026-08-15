package com.ventourkids.features.livestream.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.livestream.service.LiveKitAdminClient;
import com.ventourkids.features.livestream.service.LivestreamMetrics;
import com.ventourkids.features.livestream.service.LivestreamService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.livekit.server.WebhookReceiver;
import livekit.LivekitWebhook.WebhookEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * REST Controller nhận và xử lý Webhook từ LiveKit Server.
 *
 * <p>LiveKit gửi POST request đến {@code /api/v1/webhooks/livekit} với:
 * <ul>
 *   <li>Header {@code Authorization: [signature]}  — chữ ký SHA256 để verify.</li>
 *   <li>Body dạng Protobuf binary hoặc JSON chứa {@link WebhookEvent}.</li>
 * </ul>
 *
 * <p>Endpoint này KHÔNG yêu cầu JWT Authentication từ User — thay vào đó
 * verify chữ ký LiveKit bằng API Secret để đảm bảo request hợp lệ.</p>
 *
 * <p>Tham chiếu: {@code KTBMS-MEDIA-IMP-001} ADR-LIV-002 §C3</p>
 */
@Tag(name = "Livestream Webhook", description = "Webhook nhận sự kiện từ LiveKit Server")
@RestController
@RequestMapping("/api/v1/webhooks")
public class LivestreamWebhookController {

    private static final Logger log = LoggerFactory.getLogger(LivestreamWebhookController.class);

    private final LivestreamService livestreamService;
    private final LivestreamMetrics livestreamMetrics;
    private final WebhookReceiver webhookReceiver;

    /**
     * Constructor injection.
     *
     * <p>{@link WebhookReceiver} được khởi tạo trực tiếp vì cần API Key và Secret
     * tại thời điểm verify chữ ký — không phải Spring Bean.</p>
     *
     * @param livestreamService Service xử lý nghiệp vụ sau khi verify webhook.
     * @param apiKey            LiveKit API Key (inject từ {@code @Value}).
     * @param apiSecret         LiveKit API Secret (inject từ {@code @Value}).
     */
    public LivestreamWebhookController(
            LivestreamService livestreamService,
            LivestreamMetrics livestreamMetrics,
            @Value("${livekit.api-key}") String apiKey,
            @Value("${livekit.api-secret}") String apiSecret) {
        this.livestreamService = livestreamService;
        this.livestreamMetrics = livestreamMetrics;
        this.webhookReceiver = new WebhookReceiver(apiKey, apiSecret);
    }

    /**
     * Nhận và xử lý Webhook event từ LiveKit Server.
     *
     * <p>Luồng xử lý:
     * <ol>
     *   <li>Verify chữ ký từ header {@code Authorization} bằng {@link WebhookReceiver}.</li>
     *   <li>Parse {@link WebhookEvent} từ body.</li>
     *   <li>Nếu event là {@code egress_ended} — cập nhật S3 URL vào DB.</li>
     *   <li>Bất kỳ event nào khác — log và bỏ qua.</li>
     * </ol>
     *
     * <p><b>Lỗi verify chữ ký sẽ trả về 400</b> — không xử lý bất kỳ side effect nào.</p>
     *
     * @param body      Raw body dạng chuỗi (LiveKit gửi JSON).
     * @param authHeader Header {@code Authorization} chứa chữ ký LiveKit.
     * @return 200 OK nếu xử lý thành công.
     */
    @Operation(summary = "LiveKit Webhook — nhận sự kiện từ LiveKit Server",
               description = "Verify SHA256 signature rồi cập nhật DB. Chỉ LiveKit Server được gọi endpoint này.")
    @PostMapping(value = "/livekit", consumes = {
            MediaType.APPLICATION_JSON_VALUE,
            "application/webhook+json",
            MediaType.ALL_VALUE
    })
    public ResponseEntity<ApiResponse<Void>> handleLiveKitWebhook(
            @RequestBody String body,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {

        // 1. Verify chữ ký — reject nếu không hợp lệ
        WebhookEvent event;
        try {
            event = webhookReceiver.receive(body, authHeader);
        } catch (Exception e) {
            livestreamMetrics.incrementWebhook("signature", "failure");
            log.warn("[LiveKit Webhook] Signature verification failed: {}", e.getMessage());
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Invalid LiveKit webhook signature"));
        }

        log.info("[LiveKit Webhook] Received event: {}", event.getEvent());

        // 2. Xử lý sự kiện theo loại
        switch (event.getEvent()) {
            case "egress_ended" -> handleEgressEnded(event);
            case "room_finished" -> {
                livestreamMetrics.incrementWebhook(event.getEvent(), "success");
                log.info("[LiveKit Webhook] Room finished: {}", event.getRoom().getName());
            }
            default -> {
                livestreamMetrics.incrementWebhook(event.getEvent(), "success");
                log.debug("[LiveKit Webhook] Unhandled event type: {}", event.getEvent());
            }
        }

        return ResponseEntity.ok(ApiResponse.success("Webhook processed"));
    }

    /**
     * Xử lý sự kiện {@code egress_ended} — cập nhật S3 URL vào phiên livestream.
     *
     * <p>LiveKit Egress upload file MP4 lên S3 và báo cáo thông tin trong
     * {@code event.getEgressInfo()}. Backend cập nhật {@code s3Url} vào DB
     * để Viewer có thể phát lại sau khi tour kết thúc.</p>
     *
     * @param event {@link WebhookEvent} từ LiveKit chứa thông tin Egress Job.
     */
    private void handleEgressEnded(WebhookEvent event) {
        try {
            String egressId = event.getEgressInfo().getEgressId();
            String roomName = event.getEgressInfo().getRoomName();
            if (roomName == null || roomName.isBlank()) {
                roomName = event.hasRoom() ? event.getRoom().getName() : null;
            }
            String s3Url = LiveKitAdminClient.extractRecordingObjectKey(event.getEgressInfo())
                    .orElse(null);

            if (s3Url != null) {
                livestreamService.handleEgressEndedWebhook(egressId, s3Url, roomName);
                livestreamMetrics.incrementWebhook(event.getEvent(), "success");
                log.info("[LiveKit Webhook] Egress {} ended, S3 URL: {}", egressId, s3Url);
            } else {
                livestreamMetrics.incrementWebhook(event.getEvent(), "failure");
                log.warn("[LiveKit Webhook] Egress {} ended but no file result found "
                                + "(fileResults={} hasDeprecatedFile={})",
                        egressId,
                        event.getEgressInfo().getFileResultsCount(),
                        event.getEgressInfo().hasFile());
            }
        } catch (Exception e) {
            livestreamMetrics.incrementWebhook(event.getEvent(), "failure");
            log.error("[LiveKit Webhook] Failed to process egress_ended event: {}", e.getMessage(), e);
        }
    }
}
