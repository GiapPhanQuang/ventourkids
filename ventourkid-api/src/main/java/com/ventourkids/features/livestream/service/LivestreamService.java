package com.ventourkids.features.livestream.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.livestream.config.LiveKitConfig;
import com.ventourkids.features.livestream.dto.LivestreamInteractionResponse;
import com.ventourkids.features.livestream.dto.LivestreamSessionResponse;
import com.ventourkids.features.livestream.dto.LivestreamTokenResponse;
import com.ventourkids.features.livestream.dto.ReplaySessionResponse;
import com.ventourkids.features.livestream.dto.ReplayUrlResponse;
import com.ventourkids.features.livestream.dto.SendInteractionRequest;
import com.ventourkids.features.livestream.dto.StartLivestreamRequest;
import com.ventourkids.features.livestream.entity.InteractionType;
import com.ventourkids.features.livestream.entity.LivestreamSession;
import com.ventourkids.features.livestream.entity.LivestreamStatus;
import com.ventourkids.features.livestream.repository.LivestreamSessionRepository;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Service xử lý toàn bộ nghiệp vụ của module Livestream.
 *
 * <p>Chịu trách nhiệm:
 * <ol>
 *   <li>Tạo và đóng phòng trên LiveKit Server qua Twirp REST API.</li>
 *   <li>Khởi động Egress để tự động ghi hình ra Amazon S3 qua Twirp REST API.</li>
 *   <li>Sinh Access Token (JWT) thủ công bằng JJWT với đúng quyền cho Guide
 *       (publish) và Viewer (subscribe) — tránh vấn đề Kotlin interop của LiveKit SDK.</li>
 *   <li>Lưu và cập nhật trạng thái phiên vào PostgreSQL.</li>
 *   <li>Quản lý tương tác (chat, reaction) trong phòng.</li>
 * </ol>
 *
 * <p><b>Lý do dùng JJWT thay LiveKit SDK để build token:</b>
 * {@code io.livekit:livekit-server} v0.6.x viết bằng Kotlin với {@code VideoGrant}
 * là {@code sealed class} — các subclass không accessible từ Java theo cách thông thường.
 * JJWT tạo token theo đúng spec: {@code {iss, sub, name, video: {roomJoin, room, canPublish, canSubscribe}}}.</p>
 *
 * <p>Tham chiếu thiết kế: {@code KTBMS-MEDIA-IMP-001} §8.1</p>
 *
 * @see LivestreamSessionRepository
 * @see LiveKitConfig
 */
@Service
@Transactional
public class LivestreamService {

    private static final Logger log = LoggerFactory.getLogger(LivestreamService.class);

    private final LivestreamSessionRepository sessionRepository;
    private final LiveKitConfig liveKitConfig;
    private final RestTemplate restTemplate;
    private final LivestreamMetrics livestreamMetrics;

    /** URL WebSocket hoặc HTTP của LiveKit Server (vd: {@code ws://localhost:7880}). */
    @Value("${livekit.server-url}")
    private String livekitServerUrl;

    @Value("${aws.access-key}")
    private String awsAccessKey;

    @Value("${aws.secret-key}")
    private String awsSecretKey;

    @Value("${aws.region}")
    private String awsRegion;

    @Value("${aws.bucket-name}")
    private String awsBucketName;

    /**
     * Constructor injection — tất cả dependency bắt buộc.
     *
     * @param sessionRepository Repository cho {@link LivestreamSession}.
     * @param liveKitConfig     Cấu hình chứa API Key và Secret để build JWT.
     * @param restTemplate      HTTP client để gọi LiveKit Twirp REST API.
     */
    public LivestreamService(
            LivestreamSessionRepository sessionRepository,
            LiveKitConfig liveKitConfig,
            RestTemplate restTemplate,
            LivestreamMetrics livestreamMetrics) {
        this.sessionRepository = sessionRepository;
        this.liveKitConfig = liveKitConfig;
        this.restTemplate = restTemplate;
        this.livestreamMetrics = livestreamMetrics;
    }

    // ─────────────────────────────────────────────────────────────────────────
    // PUBLIC METHODS
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Khởi tạo phiên livestream mới cho Tour Guide.
     *
     * <p>Luồng xử lý:
     * <ol>
     *   <li>Kiểm tra không có stream nào đang {@link LivestreamStatus#LIVE} → {@code LIV-003}.</li>
     *   <li>Gọi LiveKit API tạo phòng (Twirp: {@code /twirp/livekit.RoomService/CreateRoom}).</li>
     *   <li>Khởi động Egress ghi hình ra S3 ({@code /twirp/livekit.Egress/StartRoomCompositeEgress}).</li>
     *   <li>Lưu {@link LivestreamSession} vào DB với status {@link LivestreamStatus#LIVE}.</li>
     *   <li>Sinh Access Token JWT với quyền {@code canPublish=true, canSubscribe=false}.</li>
     * </ol>
     *
     * @param tourId  UUID của tour cần phát sóng.
     * @param guideId UUID của Tour Guide (lấy từ JWT của request).
     * @return {@link LivestreamTokenResponse} chứa token và wsUrl cho LiveKit SDK.
     * @throws AppException {@code LIV-003 409} nếu đã có stream đang phát cho tour này.
     * @throws AppException {@code LIV-005 500} nếu LiveKit Server không phản hồi.
     */
    public LivestreamTokenResponse startLivestream(StartLivestreamRequest request, UUID guideId) {
        UUID tourId = request.tourId();

        // Check for existing LIVE session — if room is still active on LiveKit, resume it
        Optional<LivestreamSession> existing = sessionRepository
                .findFirstByTourIdAndGuideIdAndStatusOrderByStartedAtDesc(tourId, guideId, LivestreamStatus.LIVE);

        if (existing.isPresent()) {
            LivestreamSession liveSession = existing.get();
            if (isLiveKitRoomActive(liveSession.getLivekitRoomId())) {
                // Room still alive — issue a fresh publisher token so guide can reconnect
                String resumeToken = buildToken(guideId.toString(), liveSession.getLivekitRoomId(), true, false);
                livestreamMetrics.incrementPublish("resume", "success");
                return new LivestreamTokenResponse(liveSession.getId(), resumeToken, livekitServerUrl);
            }
            // Room is gone — mark old session ended, then fall through to create a new one
            liveSession.setStatus(LivestreamStatus.ENDED);
            sessionRepository.save(liveSession);
        }

        String roomName = java.util.UUID.randomUUID().toString();

        // 1. Tạo phòng trên LiveKit Server qua Twirp REST API
        createLiveKitRoom(roomName);

        // 2. Khởi động Egress — ghi toàn bộ phòng ra file MP4 trên S3
        String s3Key = String.format("recordings/%s/%d.mp4", tourId, Instant.now().getEpochSecond());
        String egressId = startRoomEgress(roomName, s3Key);

        // 3. Lưu phiên vào DB
        LivestreamSession session = new LivestreamSession();
        session.setTourId(tourId);
        session.setGuideId(guideId);
        session.setLivekitRoomId(roomName);
        session.setEgressId(egressId);
        session.setStatus(LivestreamStatus.LIVE);
        session.setStartedAt(Instant.now());
        session.setViewerCount(0);
        session.setTitle(request.title());
        session.setDescription(request.description());
        session.setThumbnailUrl(request.thumbnailUrl());
        session = sessionRepository.save(session);

        // 4. Sinh Access Token JWT với quyền PUBLISH (Guide)
        String token;
        try {
            token = buildToken(guideId.toString(), roomName, true, false);
        } catch (RuntimeException exception) {
            livestreamMetrics.incrementPublish("start", "failure");
            throw exception;
        }

        livestreamMetrics.incrementPublish("start", "success");
        return new LivestreamTokenResponse(session.getId(), token, livekitServerUrl);
    }

    /**
     * Sinh Access Token cho Viewer muốn xem livestream.
     *
     * <p>Chỉ trả về token nếu phiên đang ở trạng thái {@link LivestreamStatus#LIVE}.
     * Token có quyền {@code canPublish=false, canSubscribe=true}.</p>
     *
     * @param tourId UUID của tour muốn xem.
     * @param userId UUID của Viewer (lấy từ JWT).
     * @return {@link LivestreamTokenResponse} chứa subscribe token.
     * @throws AppException {@code LIV-004 404} nếu không tìm thấy stream đang phát.
     */
    @Transactional(readOnly = true)
    public LivestreamTokenResponse getViewerToken(UUID tourId, UUID userId) {
        Optional<LivestreamSession> activeSession = sessionRepository
                .findFirstByTourIdAndStatusOrderByStartedAtDesc(tourId, LivestreamStatus.LIVE);
        if (activeSession.isEmpty()) {
            livestreamMetrics.incrementRoomJoin("failure");
            throw new AppException("LIV-004", "No active livestream found for this tour", HttpStatus.NOT_FOUND);
        }

        LivestreamSession session = activeSession.get();
        String token;
        try {
            token = buildToken(userId.toString(), session.getLivekitRoomId(), false, true);
        } catch (RuntimeException exception) {
            livestreamMetrics.incrementRoomJoin("failure");
            throw exception;
        }
        livestreamMetrics.incrementRoomJoin("success");
        return new LivestreamTokenResponse(session.getId(), token, livekitServerUrl);
    }

    /**
     * Dừng phiên livestream và đóng phòng trên LiveKit.
     *
     * <p>Sau khi phòng đóng, LiveKit Egress tự động hoàn thành và gửi Webhook
     * {@code egress_ended} về backend. Backend cập nhật {@code s3Url} qua
     * {@link #handleEgressEndedWebhook(String, String)}.</p>
     *
     * @param tourId  UUID của tour cần dừng stream.
     * @param guideId UUID của Guide thực hiện lệnh dừng.
     * @throws AppException {@code LIV-004 404} nếu không tìm thấy phiên đang phát.
     * @throws AppException {@code LIV-006 403} nếu Guide không phải là người đã tạo phiên.
     */
    public void stopLivestream(UUID tourId, UUID guideId) {
        LivestreamSession session = sessionRepository
                .findFirstByTourIdAndGuideIdAndStatusOrderByStartedAtDesc(tourId, guideId, LivestreamStatus.LIVE)
                .orElseThrow(() -> new AppException(
                        "LIV-004", "No active livestream found for your account in this tour", HttpStatus.NOT_FOUND));

        // Không cần check session.getGuideId().equals(guideId) nữa vì repository query đã bao gồm guideId

        // Đóng phòng trên LiveKit — trigger Egress finalization
        try {
            deleteLiveKitRoom(session.getLivekitRoomId());
        } catch (Exception e) {
            // Log lỗi nhưng vẫn cập nhật DB để tránh session bị treo LIVE mãi
            livestreamMetrics.incrementPublish("delete_room", "failure");
            log.warn("[LivestreamService] Failed to delete LiveKit room '{}': {}", session.getLivekitRoomId(), e.getMessage());
        }

        session.setStatus(LivestreamStatus.ENDED);
        session.setEndedAt(Instant.now());
        sessionRepository.save(session);
    }

    /**
     * Xử lý sự kiện {@code egress_ended} từ LiveKit Webhook.
     *
     * <p>Được gọi bởi {@code LivestreamWebhookController} sau khi đã verify
     * chữ ký SHA256 của webhook. Cập nhật {@code s3Url} vào bản ghi phiên.</p>
     *
     * @param egressId LiveKit Egress Job ID.
     * @param s3Url    Đường dẫn file MP4 trên S3.
     */
    public void handleEgressEndedWebhook(String egressId, String s3Url) {
        sessionRepository.findByEgressId(egressId).ifPresent(session -> {
            session.setS3Url(s3Url);
            if (session.getStatus() != LivestreamStatus.ENDED) {
                session.setStatus(LivestreamStatus.ENDED);
                session.setEndedAt(Instant.now());
            }
            sessionRepository.save(session);
        });
    }

    /**
     * Lấy danh sách các phiên livestream đang phát.
     *
     * @return Danh sách các phiên đang LIVE.
     */
    @Transactional(readOnly = true)
    public List<LivestreamSessionResponse> getActiveSessions() {
        return sessionRepository.findAllByStatus(LivestreamStatus.LIVE)
                .stream()
                .map(session -> new LivestreamSessionResponse(
                        session.getId(),
                        session.getTourId(),
                        session.getGuideId(),
                        session.getTitle(),
                        session.getDescription(),
                        session.getStatus(),
                        session.getViewerCount(),
                        session.getS3Url(),
                        session.getThumbnailUrl(),
                        session.getStartedAt(),
                        session.getEndedAt()
                ))
                .toList();
    }

    /**
     * Lưu một tương tác (chat hoặc reaction) vào phiên livestream.
     *
     * @param request Thông tin tương tác cần lưu.
     * @param userId  UUID của Viewer gửi tương tác (lấy từ JWT).
     * @return {@link LivestreamInteractionResponse} đã lưu thành công.
     * @throws AppException {@code LIV-004 404} nếu session không tồn tại hoặc đã kết thúc.
     */
    public LivestreamInteractionResponse sendInteraction(SendInteractionRequest request, UUID userId) {
        LivestreamSession session = sessionRepository.findById(request.sessionId())
                .orElseThrow(() -> new AppException(
                        "LIV-004", "Livestream session not found", HttpStatus.NOT_FOUND));

        if (session.getStatus() != LivestreamStatus.LIVE) {
            throw new AppException("LIV-004", "Livestream session is not active", HttpStatus.NOT_FOUND);
        }

        UUID interactionId = UUID.randomUUID();
        java.time.Instant now = java.time.Instant.now();
        java.util.Map<String, Object> interactionMap = new java.util.LinkedHashMap<>();
        interactionMap.put("id", interactionId.toString());
        interactionMap.put("sessionId", session.getId().toString());
        interactionMap.put("userId", userId != null ? userId.toString() : null);
        interactionMap.put("senderName", request.senderName() != null ? request.senderName() : "Ẩn danh");
        interactionMap.put("senderRole", request.senderRole() != null ? request.senderRole() : "PARENT");
        interactionMap.put("type", request.type().name());
        interactionMap.put("payload", request.payload());
        interactionMap.put("createdAt", now.toString());
        session.getInteractions().add(interactionMap);
        sessionRepository.save(session);

        return new LivestreamInteractionResponse(
                interactionId,
                session.getId(),
                userId,
                (String) interactionMap.get("senderName"),
                (String) interactionMap.get("senderRole"),
                InteractionType.valueOf(request.type().name()),
                request.payload(),
                now);
    }

    /**
     * Lấy danh sách tương tác trong một phiên (phân trang, sắp xếp mới nhất trước).
     *
     * @param sessionId UUID của phiên cần lấy tương tác.
     * @param pageable  Thông tin phân trang.
     * @return Trang {@link LivestreamInteractionResponse}.
     */
    @Transactional(readOnly = true)
    public Page<LivestreamInteractionResponse> getInteractions(UUID sessionId, Pageable pageable) {
        LivestreamSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new AppException("LIV-004", "Livestream session not found", HttpStatus.NOT_FOUND));
        java.util.List<java.util.Map<String, Object>> all = session.getInteractions() != null
                ? session.getInteractions() : java.util.List.of();
        java.util.List<LivestreamInteractionResponse> responses = all.stream()
                .map(m -> mapInteractionMap(session.getId(), m))
                .toList();
        int start = (int) pageable.getOffset();
        int end = Math.min(start + pageable.getPageSize(), responses.size());
        java.util.List<LivestreamInteractionResponse> page = start >= responses.size()
                ? java.util.List.of() : responses.subList(start, end);
        return new org.springframework.data.domain.PageImpl<>(page, pageable, responses.size());
    }

    /**
     * Lấy thông tin tóm tắt của một phiên livestream đang phát theo tour.
     *
     * @param tourId UUID của tour cần tra cứu.
     * @return {@link LivestreamSessionResponse}.
     * @throws AppException {@code LIV-004 404} nếu không tìm thấy.
     */
    @Transactional(readOnly = true)
    public LivestreamSessionResponse getSessionInfo(UUID tourId) {
        LivestreamSession session = sessionRepository
                .findFirstByTourIdAndStatusOrderByStartedAtDesc(tourId, LivestreamStatus.LIVE)
                .orElseThrow(() -> new AppException(
                        "LIV-004", "No active livestream for this tour", HttpStatus.NOT_FOUND));
        return mapSession(session);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // PUBLIC — VOD Replay
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Lấy danh sách các phiên livestream đã kết thúc của một tour (VOD).
     *
     * <p>Chỉ trả về các phiên có {@link LivestreamStatus#ENDED}.
     * Client dùng danh sách này để hiển thị trang lịch sử replay.</p>
     *
     * @param tourId UUID của tour cần tra cứu.
     * @return Danh sách {@link ReplaySessionResponse} sắp xếp mới nhất trước.
     */
    @Transactional(readOnly = true)
    public List<ReplaySessionResponse> getReplaySessions(UUID tourId) {
        return sessionRepository
                .findAllByTourIdAndStatusOrderByEndedAtDesc(tourId, LivestreamStatus.ENDED)
                .stream()
                .map(this::mapReplaySession)
                .toList();
    }

    /**
     * Sinh presigned S3 URL để phát video replay của một phiên livestream.
     *
     * <p>URL có thời hạn 2 giờ. Frontend nên tự-refresh trước khi hết hạn.</p>
     *
     * @param sessionId UUID của phiên cần lấy URL.
     * @return {@link ReplayUrlResponse} chứa presigned URL và metadata.
     * @throws AppException {@code LIV-007 404} nếu session không tồn tại.
     * @throws AppException {@code LIV-008 404} nếu recording chưa sẵn sàng (s3Url chưa có).
     */
    @Transactional(readOnly = true)
    public ReplayUrlResponse getReplayPresignedUrl(UUID sessionId) {
        LivestreamSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new AppException(
                        "LIV-007", "Replay session not found", HttpStatus.NOT_FOUND));

        String s3Key = session.getS3Url();
        if (s3Key == null || s3Key.isBlank()) {
            throw new AppException(
                    "LIV-008", "Recording is not ready yet. Please try again later.", HttpStatus.NOT_FOUND);
        }

        // Sinh presigned URL qua AWS SDK v2 S3Presigner
        Duration expiry = Duration.ofHours(2);
        Instant expiresAt = Instant.now().plus(expiry);

        AwsBasicCredentials credentials = AwsBasicCredentials.create(awsAccessKey, awsSecretKey);
        try (S3Presigner presigner = S3Presigner.builder()
                .region(Region.of(awsRegion))
                .credentialsProvider(StaticCredentialsProvider.create(credentials))
                .build()) {

            GetObjectRequest getObjectRequest = GetObjectRequest.builder()
                    .bucket(awsBucketName)
                    .key(s3Key)
                    .build();

            GetObjectPresignRequest presignRequest = GetObjectPresignRequest.builder()
                    .signatureDuration(expiry)
                    .getObjectRequest(getObjectRequest)
                    .build();

            String presignedUrl = presigner.presignGetObject(presignRequest).url().toString();

            long durationSec = (session.getStartedAt() != null && session.getEndedAt() != null)
                    ? Duration.between(session.getStartedAt(), session.getEndedAt()).getSeconds()
                    : -1L;

            log.info("[LivestreamService] Generated presigned URL for session {}, expires at {}", sessionId, expiresAt);

            return new ReplayUrlResponse(
                    session.getId(),
                    presignedUrl,
                    expiresAt,
                    session.getTitle(),
                    session.getStartedAt(),
                    session.getEndedAt(),
                    durationSec
            );
        }
    }

    /**
     * Map {@link LivestreamSession} sang {@link ReplaySessionResponse} cho tính năng VOD.
     */
    private ReplaySessionResponse mapReplaySession(LivestreamSession session) {
        long durationSec = (session.getStartedAt() != null && session.getEndedAt() != null)
                ? Duration.between(session.getStartedAt(), session.getEndedAt()).getSeconds()
                : -1L;
        return new ReplaySessionResponse(
                session.getId(),
                session.getTourId(),
                session.getGuideId(),
                session.getTitle(),
                session.getDescription(),
                session.getThumbnailUrl(),
                session.getStartedAt(),
                session.getEndedAt(),
                durationSec,
                session.getS3Url() != null && !session.getS3Url().isBlank()
        );
    }

    // ─────────────────────────────────────────────────────────────────────────
    // PRIVATE — LiveKit Twirp REST API Calls
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Tạo phòng trên LiveKit Server qua Twirp REST API.
     *
     * <p>Endpoint: {@code POST /twirp/livekit.RoomService/CreateRoom}</p>
     *
     * @param roomName Tên phòng cần tạo (thường là {@code tourId}).
     * @throws AppException {@code LIV-005 500} nếu LiveKit không phản hồi hoặc báo lỗi.
     */
    private void createLiveKitRoom(String roomName) {
        try {
            String url = toHttpUrl(livekitServerUrl) + "/twirp/livekit.RoomService/CreateRoom";
            Map<String, Object> body = new HashMap<>();
            body.put("name", roomName);
            body.put("empty_timeout", 300);       // Tự đóng phòng sau 5 phút nếu không có participant
            body.put("max_participants", 1001);    // 1 Guide + 1000 Viewers

            callLiveKitApi(url, body);
            livestreamMetrics.incrementPublish("create_room", "success");
            log.info("[LivestreamService] Created LiveKit room: {}", roomName);
        } catch (AppException e) {
            livestreamMetrics.incrementPublish("create_room", "failure");
            throw e;
        } catch (Exception e) {
            livestreamMetrics.incrementPublish("create_room", "failure");
            throw new AppException("LIV-005", "Failed to create LiveKit room: " + e.getMessage(),
                    HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    /**
     * Xóa phòng trên LiveKit Server qua Twirp REST API.
     *
     * <p>Endpoint: {@code POST /twirp/livekit.RoomService/DeleteRoom}</p>
     *
     * @param roomName Tên phòng cần xóa.
     */
    private void deleteLiveKitRoom(String roomName) {
        String url = toHttpUrl(livekitServerUrl) + "/twirp/livekit.RoomService/DeleteRoom";
        Map<String, Object> body = Map.of("room", roomName);
        callLiveKitApi(url, body);
        livestreamMetrics.incrementPublish("delete_room", "success");
        log.info("[LivestreamService] Deleted LiveKit room: {}", roomName);
    }

    /**
     * Khởi động LiveKit Egress Job ghi hình phòng ra file MP4 trên Amazon S3.
     *
     * <p>Endpoint: {@code POST /twirp/livekit.Egress/StartRoomCompositeEgress}</p>
     *
     * <p>Nếu Egress fail (vd: LiveKit chưa có Egress service), hàm log cảnh báo
     * và trả về một placeholder ID thay vì crash toàn bộ flow — recording có thể
     * được bổ sung sau bằng cách manual trigger.</p>
     *
     * @param roomName Room name trên LiveKit.
     * @param s3Key    Key (đường dẫn) trên S3 cho file output MP4.
     * @return Egress Job ID từ LiveKit, hoặc UUID placeholder nếu lỗi.
     */
    private String startRoomEgress(String roomName, String s3Key) {
        try {
            String url = toHttpUrl(livekitServerUrl) + "/twirp/livekit.Egress/StartRoomCompositeEgress";

            Map<String, Object> s3Upload = new HashMap<>();
            s3Upload.put("access_key", awsAccessKey);
            s3Upload.put("secret", awsSecretKey);
            s3Upload.put("region", awsRegion);
            s3Upload.put("bucket", awsBucketName);

            Map<String, Object> fileOutput = new HashMap<>();
            fileOutput.put("filepath", s3Key);
            fileOutput.put("s3", s3Upload);

            Map<String, Object> body = new HashMap<>();
            body.put("room_name", roomName);
            body.put("file_outputs", List.of(fileOutput));

            @SuppressWarnings("unchecked")
            ResponseEntity<Map<String, Object>> response = callLiveKitApi(url, body);

            if (response.getBody() != null && response.getBody().containsKey("egress_id")) {
                String egressId = String.valueOf(response.getBody().get("egress_id"));
                livestreamMetrics.incrementPublish("egress_start", "success");
                log.info("[LivestreamService] Started egress {} for room {}", egressId, roomName);
                return egressId;
            }

            livestreamMetrics.incrementPublish("egress_start", "failure");
            return "egress-" + UUID.randomUUID();
        } catch (Exception e) {
            // Non-critical: Egress failure không nên block toàn bộ livestream flow
            livestreamMetrics.incrementPublish("egress_start", "failure");
            log.warn("[LivestreamService] Egress start failed for room '{}' (non-critical): {}", roomName, e.getMessage());
            return "egress-" + UUID.randomUUID();
        }
    }

    /**
     * Gọi LiveKit Twirp REST API với admin JWT.
     *
     * <p>Tất cả LiveKit Twirp endpoints đều dùng:
     * <ul>
     *   <li>{@code Content-Type: application/json}</li>
     *   <li>{@code Authorization: Bearer {adminToken}}</li>
     *   <li>Method: POST</li>
     * </ul>
     *
     * @param url  URL đầy đủ của Twirp endpoint.
     * @param body Request body dạng Map (sẽ được serialize thành JSON).
     * @return {@link ResponseEntity} chứa response body dạng Map.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private ResponseEntity<Map<String, Object>> callLiveKitApi(String url, Map<String, Object> body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(buildAdminToken());

        HttpEntity<Map<String, Object>> request = new HttpEntity<>(body, headers);
        ResponseEntity<Map> raw = restTemplate.postForEntity(url, request, Map.class);

        // Cast an toàn — LiveKit Twirp luôn trả về JSON object
        @SuppressWarnings("unchecked")
        Map<String, Object> responseBody = raw.getBody();
        return ResponseEntity.status(raw.getStatusCode()).body(responseBody);
    }

    /**
     * Kiểm tra xem phòng trên LiveKit còn hoạt động không.
     */
    private boolean isLiveKitRoomActive(String roomName) {
        String url = livekitServerUrl.replaceFirst("ws(s)?://", "http$1://") + "/twirp/livekit.RoomService/ListRooms";
        Map<String, Object> body = Map.of("names", List.of(roomName));
        try {
            ResponseEntity<Map<String, Object>> response = callLiveKitApi(url, body);
            if (response.getBody() != null && response.getBody().containsKey("rooms")) {
                List<?> rooms = (List<?>) response.getBody().get("rooms");
                return rooms != null && !rooms.isEmpty();
            }
        } catch (Exception e) {
            log.warn("[LivestreamService] Failed to check room status for '{}': {}", roomName, e.getMessage());
        }
        return false;
    }

    // ─────────────────────────────────────────────────────────────────────────
    // PRIVATE — JWT Token Building (JJWT)
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Sinh LiveKit Access Token JWT cho participant (Guide hoặc Viewer).
     *
     * <p><b>Format của LiveKit Access Token (theo spec chính thức):</b>
     * <pre>
     * Header: { "alg": "HS256", "typ": "JWT" }
     * Payload: {
     *   "iss": "api-key",
     *   "sub": "identity",
     *   "nbf": &lt;epoch&gt;,
     *   "exp": &lt;epoch + 4h&gt;,
     *   "name": "display-name",
     *   "video": {
     *     "roomJoin":    true,
     *     "room":        "room-name",
     *     "canPublish":  true/false,   // true cho Guide, false cho Viewer
     *     "canSubscribe": true/false   // false cho Guide, true cho Viewer
     *   }
     * }
     * </pre>
     * Ký bằng HMAC-SHA256 với API Secret.</p>
     *
     * <p><b>Lý do dùng JJWT thay LiveKit SDK:</b>
     * SDK {@code io.livekit:livekit-server} v0.6.x là Kotlin SDK — {@code VideoGrant}
     * là {@code sealed class} với constructor {@code protected}, các subclass
     * không accessible đúng cách từ Java. JJWT tạo token theo spec chính xác hơn.</p>
     *
     * @param identity     Định danh participant (userId dạng String).
     * @param roomName     Phòng được phép tham gia.
     * @param canPublish   {@code true} nếu được phép gửi media (Tour Guide).
     * @param canSubscribe {@code true} nếu được phép nhận media (Viewer).
     * @return Chuỗi JWT để LiveKit SDK kết nối.
     * @throws AppException {@code LIV-005 500} nếu không thể sinh token.
     */
    private String buildToken(String identity, String roomName, boolean canPublish, boolean canSubscribe) {
        try {
            SecretKey key = Keys.hmacShaKeyFor(
                    liveKitConfig.getApiSecret().getBytes(StandardCharsets.UTF_8));

            // Claim "video" theo đúng LiveKit Access Token spec
            Map<String, Object> videoClaims = new HashMap<>();
            videoClaims.put("roomJoin", true);
            videoClaims.put("room", roomName);
            videoClaims.put("canPublish", canPublish);
            videoClaims.put("canSubscribe", canSubscribe);
            videoClaims.put("canPublishData", true); // Cho phép gửi data message (chat, reaction qua SDK)

            Instant now = Instant.now();
            return Jwts.builder()
                    .issuer(liveKitConfig.getApiKey())        // iss = API Key
                    .subject(identity)                         // sub = participant identity
                    .claim("name", identity)                   // Display name trong phòng
                    .claim("video", videoClaims)               // LiveKit video grants
                    .issuedAt(Date.from(now))
                    .expiration(Date.from(now.plusSeconds(4 * 3600L))) // Token hạn 4 giờ
                    .signWith(key)
                    .compact();
        } catch (Exception e) {
            throw new AppException("LIV-005", "Failed to generate LiveKit token: " + e.getMessage(),
                    HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    /**
     * Sinh JWT admin token dùng để gọi LiveKit Management REST API.
     *
     * <p>Admin token có quyền: {@code roomCreate, roomAdmin, roomRecord}.
     * Thời hạn 1 giờ — đủ cho một lần gọi API.</p>
     *
     * @return Admin JWT để đặt vào header {@code Authorization: Bearer}.
     */
    private String buildAdminToken() {
        SecretKey key = Keys.hmacShaKeyFor(
                liveKitConfig.getApiSecret().getBytes(StandardCharsets.UTF_8));

        Map<String, Object> videoClaims = new HashMap<>();
        videoClaims.put("roomCreate", true);
        videoClaims.put("roomAdmin", true);
        videoClaims.put("roomRecord", true);

        Instant now = Instant.now();
        return Jwts.builder()
                .issuer(liveKitConfig.getApiKey())
                .subject("admin-service")
                .claim("video", videoClaims)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(3600L)))
                .signWith(key)
                .compact();
    }

    /**
     * Chuyển đổi WebSocket URL sang HTTP URL để gọi REST API.
     *
     * <p>LiveKit Server expose cùng port cho cả WS (signaling) và HTTP (Twirp REST).
     * Ví dụ: {@code ws://localhost:7880} → {@code http://localhost:7880}.</p>
     *
     * @param wsUrl WebSocket URL từ config (vd: {@code ws://localhost:7880}).
     * @return HTTP URL tương ứng.
     */
    private String toHttpUrl(String wsUrl) {
        return wsUrl.replace("wss://", "https://").replace("ws://", "http://");
    }

    /**
     * Lấy N phiên ENDED có recording mới nhất — toàn platform.
     * Dùng cho panel "Video đã lưu" trên Live Operations dashboard.
     *
     * @param limit Số lượng phiên tối đa cần trả về.
     * @return Danh sách {@link ReplaySessionResponse} mới nhất trước.
     */
    public List<ReplaySessionResponse> getRecentReplays(int limit) {
        return sessionRepository
                .findRecentEndedWithRecording(LivestreamStatus.ENDED,
                        org.springframework.data.domain.PageRequest.of(0, limit))
                .stream()
                .map(this::mapReplaySession)
                .toList();
    }

    // ─────────────────────────────────────────────────────────────────────────
    // PRIVATE — Entity to DTO Mappers
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Map {@link LivestreamSession} entity sang {@link LivestreamSessionResponse} DTO.
     *
     * @param session Entity cần map.
     * @return DTO response không chứa thông tin nội bộ (egressId).
     */
    private LivestreamSessionResponse mapSession(LivestreamSession session) {
        return new LivestreamSessionResponse(
                session.getId(),
                session.getTourId(),
                session.getGuideId(),
                session.getTitle(),
                session.getDescription(),
                session.getStatus(),
                session.getViewerCount(),
                session.getS3Url(),
                session.getThumbnailUrl(),
                session.getStartedAt(),
                session.getEndedAt()
        );
    }

    private LivestreamInteractionResponse mapInteractionMap(UUID sessionId, java.util.Map<String, Object> m) {
        UUID id = m.get("id") != null ? UUID.fromString(m.get("id").toString()) : UUID.randomUUID();
        UUID userId = m.get("userId") != null ? UUID.fromString(m.get("userId").toString()) : null;
        String senderName = (String) m.getOrDefault("senderName", "Ẩn danh");
        String senderRole = (String) m.getOrDefault("senderRole", "PARENT");
        InteractionType type = m.get("type") != null ? InteractionType.valueOf(m.get("type").toString()) : InteractionType.CHAT;
        String payload = (String) m.get("payload");
        java.time.Instant createdAt = m.get("createdAt") != null ? java.time.Instant.parse(m.get("createdAt").toString()) : java.time.Instant.now();
        return new LivestreamInteractionResponse(id, sessionId, userId, senderName, senderRole, type, payload, createdAt);
    }
}
