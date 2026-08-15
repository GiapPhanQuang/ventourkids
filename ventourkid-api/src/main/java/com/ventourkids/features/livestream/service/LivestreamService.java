package com.ventourkids.features.livestream.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.common.util.HashUtils;
import com.ventourkids.features.livestream.config.LiveKitConfig;
import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.repository.AccountRepository;
import com.ventourkids.features.identity.repository.TourGuideProfileRepository;
import com.ventourkids.features.livestream.dto.GuideLivestreamSetupOptionsResponse;
import com.ventourkids.features.livestream.dto.LivestreamInteractionResponse;
import com.ventourkids.features.livestream.dto.LivestreamSessionResponse;
import com.ventourkids.features.livestream.dto.LivestreamTokenResponse;
import com.ventourkids.features.livestream.dto.ParentActiveLivestreamResponse;
import com.ventourkids.features.livestream.dto.ReplaySessionResponse;
import com.ventourkids.features.livestream.dto.ReplayUrlResponse;
import com.ventourkids.features.livestream.dto.SendInteractionRequest;
import com.ventourkids.features.livestream.dto.StartLivestreamRequest;
import com.ventourkids.features.livestream.entity.InteractionType;
import com.ventourkids.features.livestream.entity.LivestreamAudienceScope;
import com.ventourkids.features.livestream.entity.LivestreamSession;
import com.ventourkids.features.livestream.entity.LivestreamSessionAudience;
import com.ventourkids.features.livestream.entity.LivestreamStatus;
import com.ventourkids.features.livestream.event.LivestreamStartedEvent;
import com.ventourkids.features.livestream.repository.LivestreamSessionAudienceRepository;
import com.ventourkids.features.livestream.repository.LivestreamSessionRepository;
import com.ventourkids.integration.kafka.KafkaEventPublisher;
import com.ventourkids.features.media.service.TourMediaService;
import com.ventourkids.features.notification.entity.NotificationCategory;
import com.ventourkids.features.notification.entity.NotificationPriority;
import com.ventourkids.features.notification.entity.NotificationType;
import com.ventourkids.features.notification.service.NotificationService;
import com.ventourkids.features.tracking.service.CheckpointProgressService;
import com.ventourkids.management.operationplan.entity.OperationCheckpoint;
import com.ventourkids.management.operationplan.entity.OperationVehicle;
import com.ventourkids.management.operationplan.repository.OperationCheckpointRepository;
import com.ventourkids.management.operationplan.repository.OperationPlanItemRepository;
import com.ventourkids.management.operationplan.entity.OperationPlanItem;
import com.ventourkids.management.operationplan.service.OperationPlanExecutionService;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

import javax.crypto.SecretKey;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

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
    private static final ObjectMapper JSON = new ObjectMapper();
    /** ~3 minutes — S3 upload after stop can exceed 60s on LiveKit Cloud. */
    private static final int EGRESS_POLL_ATTEMPTS = 36;
    private static final long EGRESS_POLL_INTERVAL_MS = 5_000L;

    private final LivestreamSessionRepository sessionRepository;
    private final LivestreamSessionAudienceRepository audienceRepository;
    private final LiveKitConfig liveKitConfig;
    private final LiveKitAdminClient liveKitAdminClient;
    private final LivestreamAccessService accessService;
    private final OperationCheckpointRepository checkpointRepository;
    private final OperationPlanItemRepository planItemRepository;
    private final OperationVehicleRepository vehicleRepository;
    private final TourGuideProfileRepository tourGuideProfileRepository;
    private final AccountRepository accountRepository;
    private final KafkaEventPublisher kafkaEventPublisher;
    private final NotificationService notificationService;
    private final JdbcTemplate jdbcTemplate;
    private final CheckpointProgressService checkpointProgressService;
    private final TourMediaService tourMediaService;

    @Value("${aws.access-key}")
    private String awsAccessKey;

    @Value("${aws.secret-key}")
    private String awsSecretKey;

    @Value("${aws.region}")
    private String awsRegion;

    @Value("${aws.bucket-name}")
    private String awsBucketName;

    @Value("${livestream.recording.retention-days:30}")
    private int recordingRetentionDays;

    @Value("${livestream.recording.retention-policy:DELETE_AFTER_RETENTION}")
    private String recordingRetentionPolicy;

    @Value("${livestream.recording.presigned-url-ttl-minutes:120}")
    private long replayUrlTtlMinutes;

    /**
     * Constructor injection — tất cả dependency bắt buộc.
     *
     * @param sessionRepository Repository cho {@link LivestreamSession}.
     * @param liveKitConfig     Cấu hình chứa API Key và Secret để build JWT.
     * @param liveKitAdminClient LiveKit Server SDK wrapper for room/egress APIs.
     */
    public LivestreamService(
            LivestreamSessionRepository sessionRepository,
            LivestreamSessionAudienceRepository audienceRepository,
            LiveKitConfig liveKitConfig,
            LiveKitAdminClient liveKitAdminClient,
            LivestreamAccessService accessService,
            OperationCheckpointRepository checkpointRepository,
            OperationPlanItemRepository planItemRepository,
            OperationVehicleRepository vehicleRepository,
            TourGuideProfileRepository tourGuideProfileRepository,
            AccountRepository accountRepository,
            KafkaEventPublisher kafkaEventPublisher,
            NotificationService notificationService,
            JdbcTemplate jdbcTemplate,
            CheckpointProgressService checkpointProgressService,
            TourMediaService tourMediaService) {
        this.sessionRepository = sessionRepository;
        this.audienceRepository = audienceRepository;
        this.liveKitConfig = liveKitConfig;
        this.liveKitAdminClient = liveKitAdminClient;
        this.accessService = accessService;
        this.checkpointRepository = checkpointRepository;
        this.planItemRepository = planItemRepository;
        this.vehicleRepository = vehicleRepository;
        this.tourGuideProfileRepository = tourGuideProfileRepository;
        this.accountRepository = accountRepository;
        this.kafkaEventPublisher = kafkaEventPublisher;
        this.notificationService = notificationService;
        this.jdbcTemplate = jdbcTemplate;
        this.checkpointProgressService = checkpointProgressService;
        this.tourMediaService = tourMediaService;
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
     *   <li>Sinh Access Token JWT với quyền {@code canPublish=true, canSubscribe=true}
     *       (subscribe cần để Guide nhận chat/reaction data từ phụ huynh).</li>
     * </ol>
     *
     * @param tourId  UUID của tour cần phát sóng.
     * @param guideId UUID của Tour Guide (lấy từ JWT của request).
     * @return {@link LivestreamTokenResponse} chứa token và wsUrl cho LiveKit SDK.
     * @throws AppException {@code LIV-003 409} nếu đã có stream đang phát cho tour này.
     * @throws AppException {@code LIV-005 500} nếu LiveKit Server không phản hồi.
     */
    public LivestreamTokenResponse startLivestream(StartLivestreamRequest request, UUID guideId) {
        PlannedLivestreamItem item = loadPlannedLivestreamItem(request.planItemId());
        UUID tourId = item.operationPlanId();
        UUID operationVehicleId = item.operationVehicleId();
        UUID checkpointId = item.checkpointId();
        // Guide mobile chọn audience lúc start — ưu tiên request; thiếu thì lấy từ plan item.
        LivestreamAudienceScope audienceScope = request.audienceScope() != null
                ? request.audienceScope()
                : item.audienceScope();
        List<UUID> audienceVehicleIds = request.audienceVehicleIds() != null
                && !request.audienceVehicleIds().isEmpty()
                ? List.copyOf(request.audienceVehicleIds())
                : item.audienceVehicleIds();
        validateLegacyLivestreamFields(request, item);
        ensurePlanExecutable(tourId);

        accessService.assertCanStartGuide(guideId, tourId, operationVehicleId);
        accessService.validateCheckpointOnTour(tourId, checkpointId);
        accessService.validateAudienceVehicles(tourId, operationVehicleId, audienceScope, audienceVehicleIds);
        checkpointProgressService.assertCheckpointActionsOpen(tourId, operationVehicleId, checkpointId);

        Optional<LivestreamSession> existing = sessionRepository
                .findFirstByTourIdAndOperationVehicleIdAndStatusOrderByStartedAtDesc(
                        tourId, operationVehicleId, LivestreamStatus.LIVE);

        if (existing.isPresent()) {
            LivestreamSession liveSession = existing.get();
            if (liveSession.getGuideId().equals(guideId)
                    && request.planItemId().equals(liveSession.getOperationPlanItemId())
                    && isLiveKitRoomActive(liveSession.getLivekitRoomId())) {
                String resumeToken = buildToken(guideId.toString(), liveSession.getLivekitRoomId(), true, true);
                return new LivestreamTokenResponse(
                        liveSession.getId(), resumeToken, liveKitAdminClient.getServerUrl(),
                        OperationPlanExecutionService.scheduleWarning(
                                item.plannedStart(), item.plannedEnd(), liveSession.getStartedAt()));
            }
            if (liveSession.getGuideId().equals(guideId)) {
                String previousEgressId = liveSession.getEgressId();
                try {
                    liveKitAdminClient.stopEgress(previousEgressId);
                    liveKitAdminClient.deleteRoom(liveSession.getLivekitRoomId());
                } catch (Exception e) {
                    log.warn("[LivestreamService] Failed to stop previous LiveKit room '{}': {}",
                            liveSession.getLivekitRoomId(), e.getMessage());
                }
                liveSession.setStatus(LivestreamStatus.ENDED);
                liveSession.setEndedAt(Instant.now());
                sessionRepository.save(liveSession);
                scheduleEgressFinalization(previousEgressId);
            } else {
                throw new AppException(
                        "LIV_ALREADY_LIVE_ON_VEHICLE",
                        "This vehicle already has an active livestream",
                        HttpStatus.CONFLICT);
            }
        }

        if (sessionRepository.existsByTourIdAndOperationVehicleIdAndStatus(
                tourId, operationVehicleId, LivestreamStatus.LIVE)) {
            throw new AppException(
                    "LIV_ALREADY_LIVE_ON_VEHICLE",
                    "This vehicle already has an active livestream",
                    HttpStatus.CONFLICT);
        }

        String roomName = UUID.randomUUID().toString();
        liveKitAdminClient.createRoom(roomName);

        String s3Key = String.format(
                "recordings/%s/%s/%s/%d.mp4",
                tourId, operationVehicleId, checkpointId, Instant.now().getEpochSecond());
        String egressId = liveKitAdminClient.startRoomCompositeEgress(
                roomName, s3Key, awsAccessKey, awsSecretKey, awsRegion, awsBucketName);

        LivestreamSession session = new LivestreamSession();
        session.setTourId(tourId);
        session.setOperationVehicleId(operationVehicleId);
        session.setCheckpointId(checkpointId);
        session.setOperationPlanItemId(request.planItemId());
        session.setAudienceScope(audienceScope);
        session.setGuideId(guideId);
        session.setLivekitRoomId(roomName);
        session.setEgressId(egressId);
        session.setStatus(LivestreamStatus.LIVE);
        session.setStartedAt(Instant.now());
        session.setViewerCount(0);
        session.setTitle(item.title());
        session.setDescription(request.description());
        session.setThumbnailUrl(request.thumbnailUrl());
        session = sessionRepository.save(session);

        saveAudienceVehicles(session.getId(), audienceScope, operationVehicleId, audienceVehicleIds);
        publishLivestreamStartedEvent(session, audienceVehicleIds);
        String scheduleWarning = OperationPlanExecutionService.scheduleWarning(
                item.plannedStart(), item.plannedEnd(), session.getStartedAt());
        if (scheduleWarning != null) {
            writeScheduleAudit(session, request.planItemId(), scheduleWarning);
        }

        String token = buildToken(guideId.toString(), roomName, true, true);
        return new LivestreamTokenResponse(
                session.getId(), token, liveKitAdminClient.getServerUrl(),
                scheduleWarning);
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
    public LivestreamTokenResponse getViewerToken(UUID tourId, UUID userId, UUID sessionId) {
        LivestreamSession session = resolveWatchableSession(tourId, userId, sessionId);
        String token = buildToken(userId.toString(), session.getLivekitRoomId(), false, true);
        recordLivestreamAudit(session, userId, "VIEWER_TOKEN_ISSUED", liveViewerAuditPayload(session));
        return new LivestreamTokenResponse(session.getId(), token, liveKitAdminClient.getServerUrl(), null);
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
        String egressId = session.getEgressId();
        String roomName = session.getLivekitRoomId();
        try {
            liveKitAdminClient.stopEgress(egressId);
            liveKitAdminClient.deleteRoom(roomName);
        } catch (Exception e) {
            log.warn("[LivestreamService] Failed to stop LiveKit room '{}': {}",
                    roomName, e.getMessage());
        }

        session.setStatus(LivestreamStatus.ENDED);
        session.setEndedAt(Instant.now());
        sessionRepository.save(session);

        scheduleEgressFinalization(egressId, roomName);
    }

    private void scheduleEgressFinalization(String egressId) {
        scheduleEgressFinalization(egressId, null);
    }

    private void scheduleEgressFinalization(String egressId, String roomName) {
        if (LiveKitAdminClient.isPlaceholderEgressId(egressId)) {
            return;
        }
        Runnable pollTask = () -> pollEgressUntilReady(egressId, roomName);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    CompletableFuture.runAsync(pollTask);
                }
            });
            return;
        }
        CompletableFuture.runAsync(pollTask);
    }

    private void pollEgressUntilReady(String egressId, String roomName) {
        for (int attempt = 1; attempt <= EGRESS_POLL_ATTEMPTS; attempt++) {
            try {
                LiveKitAdminClient.EgressRecordingLookup lookup =
                        liveKitAdminClient.lookupEgressRecording(egressId, roomName);
                if (lookup.state() == LiveKitAdminClient.EgressRecordingState.READY
                        && lookup.s3Key() != null) {
                    String resolvedEgressId = lookup.egressId() != null ? lookup.egressId() : egressId;
                    handleEgressEndedWebhook(resolvedEgressId, lookup.s3Key(), roomName);
                    log.info("[LivestreamService] Egress {} finalized via polling (attempt {})",
                            resolvedEgressId, attempt);
                    return;
                }
                if (lookup.state() == LiveKitAdminClient.EgressRecordingState.UNAVAILABLE
                        || lookup.state() == LiveKitAdminClient.EgressRecordingState.PLACEHOLDER) {
                    log.warn("[LivestreamService] Egress {} will not produce a recording: {}",
                            egressId, lookup.detail());
                    return;
                }
                Thread.sleep(EGRESS_POLL_INTERVAL_MS);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception e) {
                log.warn("[LivestreamService] Egress poll {}/{} failed for {}: {}",
                        attempt, EGRESS_POLL_ATTEMPTS, egressId, e.getMessage());
            }
        }
        log.warn("[LivestreamService] Timed out waiting for egress {} to upload recording to S3 "
                        + "(~{}s). Opening VOD later will retry LiveKit lookup. Check LiveKit Cloud egress "
                        + "status and AWS IAM PutObject on bucket '{}'.",
                egressId,
                (EGRESS_POLL_ATTEMPTS * EGRESS_POLL_INTERVAL_MS) / 1000,
                System.getenv().getOrDefault("AWS_BUCKET_NAME", "AWS_BUCKET_NAME"));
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
        handleEgressEndedWebhook(egressId, s3Url, null);
    }

    public void handleEgressEndedWebhook(String egressId, String s3Url, String roomName) {
        Optional<LivestreamSession> found = Optional.empty();
        if (StringUtils.hasText(egressId)) {
            found = sessionRepository.findByEgressId(egressId);
        }
        if (found.isEmpty() && StringUtils.hasText(roomName)) {
            found = sessionRepository.findByLivekitRoomId(roomName);
        }
        if (found.isEmpty()) {
            log.warn("[LivestreamService] egress_ended for unknown egress {} room {}", egressId, roomName);
            return;
        }
        LivestreamSession session = found.get();
        if (StringUtils.hasText(egressId) && !egressId.equals(session.getEgressId())) {
            session.setEgressId(egressId);
        }
        applyRecordingReady(session, s3Url);
        recordLivestreamAudit(session, session.getGuideId(), "RECORDING_READY",
                recordingReadyAuditPayload(session, session.getS3Url()));
    }

    /**
     * Lấy danh sách các phiên livestream đang phát.
     *
     * @return Danh sách các phiên đang LIVE.
     */
    @Transactional(readOnly = true)
    public List<LivestreamSessionResponse> getActiveSessions(UUID tourId, UUID accountId) {
        List<LivestreamSession> sessions = tourId == null
                ? sessionRepository.findAllByStatus(LivestreamStatus.LIVE)
                : sessionRepository.findAllByTourIdAndStatusOrderByStartedAtDesc(tourId, LivestreamStatus.LIVE);
        return sessions.stream()
                .filter(session -> accountId == null || accessService.canWatchSession(accountId, session))
                .map(this::mapSession)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ParentActiveLivestreamResponse> listActiveSessionsForParent(UUID accountId) {
        return sessionRepository.findAllByStatus(LivestreamStatus.LIVE).stream()
                .filter(session -> accessService.canWatchSession(accountId, session))
                .map(session -> mapParentActiveSession(session))
                .toList();
    }

    @Transactional(readOnly = true)
    public GuideLivestreamSetupOptionsResponse getGuideSetupOptions(UUID tourId, UUID guideAccountId) {
        return getGuideSetupOptions(tourId, guideAccountId, null);
    }

    public GuideLivestreamSetupOptionsResponse getGuideSetupOptions(
            UUID tourId, UUID guideAccountId, UUID includePlanItemId) {
        List<OperationVehicle> vehicleEntities =
                vehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(tourId);
        if (vehicleEntities.isEmpty()) {
            throw new AppException(
                    "LIV-008", "No vehicles configured for this tour", HttpStatus.NOT_FOUND);
        }

        List<GuideLivestreamSetupOptionsResponse.LivestreamSetupCheckpointOption> checkpoints =
                checkpointRepository.findByOperationPlanIdOrderBySortOrderAsc(tourId).stream()
                        .map(cp -> new GuideLivestreamSetupOptionsResponse.LivestreamSetupCheckpointOption(
                                cp.getId(), cp.getName(), cp.getSortOrder()))
                        .toList();

        List<GuideLivestreamSetupOptionsResponse.LivestreamSetupVehicleOption> vehicles =
                vehicleEntities.stream()
                        .map(v -> new GuideLivestreamSetupOptionsResponse.LivestreamSetupVehicleOption(
                                v.getId(), formatVehicleLabel(v)))
                        .toList();

        List<UUID> myVehicleIds = accessService.findGuideVehicleIds(guideAccountId, tourId);

        List<GuideLivestreamSetupOptionsResponse.LivestreamSetupPlanItemOption> planItems =
                loadGuideLivestreamItems(tourId, myVehicleIds, includePlanItemId, checkpoints, vehicles);
        return new GuideLivestreamSetupOptionsResponse(
                tourId, checkpoints, vehicles, myVehicleIds, planItems);
    }

    private PlannedLivestreamItem loadPlannedLivestreamItem(UUID planItemId) {
        OperationPlanItem entity = planItemRepository.findById(planItemId)
                .filter(value -> "LIVESTREAM".equals(value.getItemKind()))
                .orElseThrow(() -> new AppException(
                        "LIV_PLAN_ITEM_INVALID",
                        "Livestream plan item not found",
                        HttpStatus.NOT_FOUND));
        Map<String, Object> config = readPlanItemConfig(entity.getLivestreamConfig());
        LivestreamAudienceScope scope;
        try {
            scope = parseAudienceScope(String.valueOf(config.getOrDefault("audienceScope", "VEHICLE")));
        } catch (IllegalArgumentException exception) {
            throw new AppException(
                    "LIV_PLAN_ITEM_INCOMPLETE",
                    "Livestream audienceScope is invalid",
                    HttpStatus.CONFLICT);
        }
        List<UUID> audienceVehicleIds = parseAudienceVehicleIds(config);
        PlannedLivestreamItem item = new PlannedLivestreamItem(
                entity.getId(), entity.getOperationPlanId(), entity.getAnchorCheckpointId(),
                entity.getOperationVehicleId(), entity.getTitle(), entity.getPlannedStart(),
                entity.getPlannedEnd(), scope, audienceVehicleIds);
        if (item.checkpointId() == null || item.operationVehicleId() == null) {
            throw new AppException(
                    "LIV_PLAN_ITEM_INCOMPLETE",
                    "Livestream plan item is missing checkpoint or vehicle",
                    HttpStatus.CONFLICT);
        }
        return item;
    }

    private List<GuideLivestreamSetupOptionsResponse.LivestreamSetupPlanItemOption>
            loadGuideLivestreamItems(
                    UUID tourId,
                    List<UUID> myVehicleIds,
                    UUID includePlanItemId,
                    List<GuideLivestreamSetupOptionsResponse.LivestreamSetupCheckpointOption> checkpoints,
                    List<GuideLivestreamSetupOptionsResponse.LivestreamSetupVehicleOption> vehicles) {
        Map<UUID, String> checkpointNames = checkpoints.stream()
                .collect(Collectors.toMap(
                        GuideLivestreamSetupOptionsResponse.LivestreamSetupCheckpointOption::id,
                        GuideLivestreamSetupOptionsResponse.LivestreamSetupCheckpointOption::name,
                        (left, right) -> left));
        Map<UUID, String> vehicleLabels = vehicles.stream()
                .collect(Collectors.toMap(
                        GuideLivestreamSetupOptionsResponse.LivestreamSetupVehicleOption::id,
                        GuideLivestreamSetupOptionsResponse.LivestreamSetupVehicleOption::label,
                        (left, right) -> left));
        return planItemRepository.findByOperationPlanIdAndItemKindOrderBySortOrderAsc(
                        tourId, "LIVESTREAM").stream()
                .filter(item -> shouldIncludeLivestreamItem(item, myVehicleIds, includePlanItemId))
                .map(item -> {
                    Map<String, Object> config = readPlanItemConfig(item.getLivestreamConfig());
                    List<UUID> audiences = parseAudienceVehicleIds(config);
                    return new GuideLivestreamSetupOptionsResponse.LivestreamSetupPlanItemOption(
                            item.getId(), item.getAnchorCheckpointId(), item.getOperationVehicleId(),
                            item.getTitle(), item.getPlannedStart(), item.getPlannedEnd(),
                            String.valueOf(config.getOrDefault("audienceScope", "VEHICLE")),
                            audiences,
                            checkpointNames.get(item.getAnchorCheckpointId()),
                            vehicleLabels.get(item.getOperationVehicleId()));
                })
                .toList();
    }

    private static boolean shouldIncludeLivestreamItem(
            OperationPlanItem item, List<UUID> myVehicleIds, UUID includePlanItemId) {
        if (includePlanItemId != null && includePlanItemId.equals(item.getId())) {
            return true;
        }
        if (myVehicleIds == null || myVehicleIds.isEmpty()) {
            return true;
        }
        return item.getOperationVehicleId() != null && myVehicleIds.contains(item.getOperationVehicleId());
    }

    private static LivestreamAudienceScope parseAudienceScope(String raw) {
        if (raw == null || raw.isBlank()) {
            return LivestreamAudienceScope.VEHICLE;
        }
        String normalized = raw.trim();
        // Legacy alias từ ready-gate cũ.
        if ("ALL_TOUR".equalsIgnoreCase(normalized)) {
            return LivestreamAudienceScope.TOUR;
        }
        return LivestreamAudienceScope.valueOf(normalized);
    }

    private Map<String, Object> readPlanItemConfig(String raw) {
        if (!StringUtils.hasText(raw)) {
            return Map.of();
        }
        try {
            return JSON.readValue(raw, new TypeReference<Map<String, Object>>() {});
        } catch (Exception exception) {
            throw new AppException(
                    "LIV_PLAN_ITEM_INCOMPLETE",
                    "Livestream config is invalid",
                    HttpStatus.CONFLICT);
        }
    }

    private List<UUID> parseAudienceVehicleIds(Map<String, Object> config) {
        if (!(config.get("audienceVehicleIds") instanceof List<?> values)) {
            return List.of();
        }
        try {
            return values.stream().map(String::valueOf).map(UUID::fromString).toList();
        } catch (IllegalArgumentException exception) {
            throw new AppException(
                    "LIV_PLAN_ITEM_INCOMPLETE",
                    "Livestream audienceVehicleIds contains an invalid vehicle id",
                    HttpStatus.CONFLICT);
        }
    }

    private void writeScheduleAudit(
            LivestreamSession session, UUID planItemId, String scheduleWarning) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("planItemId", planItemId);
        payload.put("operationPlanId", session.getTourId());
        payload.put("checkpointId", session.getCheckpointId());
        payload.put("operationVehicleId", session.getOperationVehicleId());
        payload.put("scheduleWarning", scheduleWarning);
        jdbcTemplate.update("""
                INSERT INTO audit_logs
                    (id, domain, action, actor_account_id, target_id, target_type, payload, created_at)
                VALUES (?, 'LIVESTREAM', 'SESSION_STARTED_OUTSIDE_SCHEDULE', ?, ?, 'LIVESTREAM_SESSION', ?::jsonb, now())
                """,
                UUID.randomUUID(),
                session.getGuideId(),
                session.getId(),
                toJson(payload));
    }

    private void validateLegacyLivestreamFields(
            StartLivestreamRequest request, PlannedLivestreamItem item) {
        if (request.tourId() != null && !request.tourId().equals(item.operationPlanId())
                || request.operationVehicleId() != null
                        && !request.operationVehicleId().equals(item.operationVehicleId())
                || request.checkpointId() != null
                        && !request.checkpointId().equals(item.checkpointId())) {
            throw new AppException(
                    "LIV_PLAN_ITEM_MISMATCH",
                    "Legacy tour/checkpoint/vehicle fields do not match planItemId",
                    HttpStatus.BAD_REQUEST);
        }
    }

    private void ensurePlanExecutable(UUID operationPlanId) {
        String status = jdbcTemplate.queryForObject(
                "SELECT status FROM operation_plans WHERE id = ?",
                String.class,
                operationPlanId);
        if (!List.of("READY", "IN_PROGRESS").contains(status)) {
            throw new AppException(
                    "LIV_PLAN_NOT_EXECUTABLE",
                    "Operation plan must be READY or IN_PROGRESS",
                    HttpStatus.CONFLICT);
        }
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
        // Copy the JSONB list so Hibernate dirty-checks and persists the new interaction.
        java.util.List<java.util.Map<String, Object>> next =
                new java.util.ArrayList<>(session.getInteractions());
        next.add(interactionMap);
        session.setInteractions(next);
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
    public LivestreamSessionResponse getSessionInfo(UUID tourId, UUID sessionId, UUID accountId) {
        LivestreamSession session;
        if (sessionId != null) {
            session = sessionRepository.findById(sessionId)
                    .filter(s -> tourId.equals(s.getTourId()))
                    .filter(s -> s.getStatus() == LivestreamStatus.LIVE)
                    .orElseThrow(() -> new AppException(
                            "LIV-004", "No active livestream for this tour", HttpStatus.NOT_FOUND));
        } else {
            List<LivestreamSession> watchable = sessionRepository
                    .findAllByTourIdAndStatusOrderByStartedAtDesc(tourId, LivestreamStatus.LIVE)
                    .stream()
                    .filter(s -> accessService.canWatchSession(accountId, s))
                    .toList();
            if (watchable.isEmpty()) {
                throw new AppException(
                        "LIV-004", "No active livestream for this tour", HttpStatus.NOT_FOUND);
            }
            session = watchable.get(0);
        }
        accessService.assertCanWatch(accountId, session);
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
    @Transactional
    public List<ReplaySessionResponse> getReplaySessions(UUID tourId, UUID accountId) {
        return sessionRepository
                .findAllByTourIdAndStatusOrderByEndedAtDesc(tourId, LivestreamStatus.ENDED)
                .stream()
                .filter(session -> accessService.canWatchReplay(accountId, session))
                .map(this::reconcileAndMapReplaySession)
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
    public ReplayUrlResponse getReplayPresignedUrl(UUID sessionId, UUID accountId) {
        LivestreamSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new AppException(
                        "LIV-007", "Replay session not found", HttpStatus.NOT_FOUND));
        accessService.assertCanWatchReplay(accountId, session);

        // If stop-time polling / webhook missed the upload, recover from LiveKit now.
        session = tryFinalizeRecording(session, true);

        String s3Key = session.getS3Url();
        if (s3Key == null || s3Key.isBlank()) {
            throw new AppException(
                    "LIV-008", "Recording is not ready yet. Please try again later.", HttpStatus.NOT_FOUND);
        }
        s3Key = normalizeRecordingKey(s3Key);
        ensureRecordingNotExpired(session);

        // Sinh presigned URL qua AWS SDK v2 S3Presigner
        Duration expiry = Duration.ofMinutes(normalizedReplayUrlTtlMinutes());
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

            recordLivestreamAudit(session, accountId, "REPLAY_URL_ISSUED",
                    replayUrlAuditPayload(session, s3Key, expiresAt, expiry));

            return new ReplayUrlResponse(
                    session.getId(),
                    presignedUrl,
                    expiresAt,
                    session.getTitle(),
                    session.getStartedAt(),
                    session.getEndedAt(),
                    durationSec,
                    session.getRecordingReadyAt(),
                    session.getRecordingRetentionExpiresAt(),
                    session.getRecordingRetentionDays(),
                    session.getRecordingRetentionPolicy()
            );
        }
    }

    /**
     * Map {@link LivestreamSession} sang {@link ReplaySessionResponse} cho tính năng VOD.
     */
    private ReplaySessionResponse reconcileAndMapReplaySession(LivestreamSession session) {
        LivestreamSession current = tryFinalizeRecording(session, false);
        return mapReplaySession(current);
    }

    /**
     * If LiveKit already finished uploading but webhook/poll missed it, attach s3 key now.
     *
     * @param waitForCompletion when true (opening a VOD player), retry briefly while egress is still pending
     */
    private LivestreamSession tryFinalizeRecording(LivestreamSession session, boolean waitForCompletion) {
        if (session == null) {
            return session;
        }
        if (session.getS3Url() != null && !session.getS3Url().isBlank()) {
            return session;
        }
        String egressId = session.getEgressId();
        if (LiveKitAdminClient.isPlaceholderEgressId(egressId)) {
            return session;
        }

        int attempts = waitForCompletion ? 8 : 1;
        long delayMs = waitForCompletion ? 2_500L : 0L;
        for (int attempt = 1; attempt <= attempts; attempt++) {
            LiveKitAdminClient.EgressRecordingLookup lookup =
                    liveKitAdminClient.lookupEgressRecording(egressId, session.getLivekitRoomId());
            if (lookup.state() == LiveKitAdminClient.EgressRecordingState.READY && lookup.s3Key() != null) {
                applyRecordingReady(session, lookup.s3Key());
                if (lookup.egressId() != null && !lookup.egressId().equals(egressId)) {
                    session.setEgressId(lookup.egressId());
                    sessionRepository.save(session);
                }
                recordLivestreamAudit(session, session.getGuideId(), "RECORDING_READY",
                        recordingReadyAuditPayload(session, session.getS3Url()));
                return sessionRepository.findById(session.getId()).orElse(session);
            }
            if (lookup.state() != LiveKitAdminClient.EgressRecordingState.PENDING || attempt == attempts) {
                return session;
            }
            try {
                Thread.sleep(delayMs);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return session;
            }
        }
        return session;
    }

    private void applyRecordingReady(LivestreamSession session, String s3Url) {
        String s3Key = normalizeRecordingKey(s3Url);
        Instant now = Instant.now();
        int retentionDays = normalizedRetentionDays();
        session.setS3Url(s3Key);
        session.setRecordingReadyAt(now);
        session.setRecordingRetentionDays(retentionDays);
        session.setRecordingRetentionPolicy(normalizedRetentionPolicy());
        session.setRecordingRetentionExpiresAt(now.plus(Duration.ofDays(retentionDays)));
        if (session.getStatus() != LivestreamStatus.ENDED) {
            session.setStatus(LivestreamStatus.ENDED);
            session.setEndedAt(now);
        }
        sessionRepository.save(session);
        publishRecordingToMediaTimeline(session);
    }

    private void publishRecordingToMediaTimeline(LivestreamSession session) {
        try {
            tourMediaService.publishLivestreamRecording(
                    session.getTourId(),
                    session.getId(),
                    session.getGuideId(),
                    session.getCheckpointId(),
                    session.getTitle(),
                    session.getS3Url(),
                    session.getStartedAt() != null ? session.getStartedAt() : session.getRecordingReadyAt(),
                    session.getThumbnailUrl());
        } catch (RuntimeException exception) {
            log.warn("[LivestreamService] Unable to publish livestream VOD {} to media timeline: {}",
                    session.getId(), exception.getMessage());
        }
    }

    private ReplaySessionResponse mapReplaySession(LivestreamSession session) {
        long durationSec = (session.getStartedAt() != null && session.getEndedAt() != null)
                ? Duration.between(session.getStartedAt(), session.getEndedAt()).getSeconds()
                : -1L;
        boolean hasRecording = session.getS3Url() != null && !session.getS3Url().isBlank();
        String recordingStatus = resolveRecordingStatus(session, hasRecording);
        return new ReplaySessionResponse(
                session.getId(),
                session.getTourId(),
                session.getOperationPlanItemId(),
                session.getGuideId(),
                session.getOperationVehicleId(),
                session.getCheckpointId(),
                session.getAudienceScope(),
                session.getTitle(),
                session.getDescription(),
                session.getThumbnailUrl(),
                session.getStartedAt(),
                session.getEndedAt(),
                durationSec,
                hasRecording,
                recordingStatus,
                session.getRecordingReadyAt(),
                session.getRecordingRetentionExpiresAt(),
                session.getRecordingRetentionDays(),
                session.getRecordingRetentionPolicy()
        );
    }

    private String resolveRecordingStatus(LivestreamSession session, boolean hasRecording) {
        if (hasRecording) {
            return "READY";
        }
        if (LiveKitAdminClient.isPlaceholderEgressId(session.getEgressId())) {
            // AWS/LiveKit egress never started — will never become playable.
            return "UNAVAILABLE";
        }
        Instant endedAt = session.getEndedAt();
        if (endedAt != null && endedAt.isBefore(Instant.now().minus(Duration.ofMinutes(30)))) {
            // Poll/webhook already had time; treat as permanently missing for parents.
            return "UNAVAILABLE";
        }
        return "PROCESSING";
    }

    private String normalizeRecordingKey(String raw) {
        if (!StringUtils.hasText(raw)) {
            throw new AppException(
                    "LIV_RECORDING_KEY_INVALID",
                    "Recording object key is missing",
                    HttpStatus.BAD_REQUEST);
        }

        String key = raw.trim().replace('\\', '/');
        if (key.startsWith("s3://")) {
            URI uri = URI.create(key);
            if (StringUtils.hasText(uri.getHost())
                    && StringUtils.hasText(awsBucketName)
                    && !awsBucketName.equals(uri.getHost())) {
                throw new AppException(
                        "LIV_RECORDING_BUCKET_MISMATCH",
                        "Recording object belongs to a different S3 bucket",
                        HttpStatus.BAD_REQUEST);
            }
            key = trimLeadingSlash(uri.getPath());
        } else if (key.startsWith("http://") || key.startsWith("https://")) {
            URI uri = URI.create(key);
            key = trimLeadingSlash(uri.getPath());
            if (StringUtils.hasText(awsBucketName) && key.startsWith(awsBucketName + "/")) {
                key = key.substring(awsBucketName.length() + 1);
            }
        } else {
            key = trimLeadingSlash(key);
        }

        int recordingsIdx = key.indexOf("recordings/");
        if (recordingsIdx > 0) {
            key = key.substring(recordingsIdx);
        }

        if (!key.startsWith("recordings/")
                || key.contains("..")
                || !key.toLowerCase().endsWith(".mp4")) {
            throw new AppException(
                    "LIV_RECORDING_KEY_INVALID",
                    "Recording object key is outside the livestream recording namespace",
                    HttpStatus.BAD_REQUEST);
        }
        return key;
    }

    private String trimLeadingSlash(String value) {
        String out = value == null ? "" : value.trim();
        while (out.startsWith("/")) {
            out = out.substring(1);
        }
        return out;
    }

    private void ensureRecordingNotExpired(LivestreamSession session) {
        Instant expiresAt = session.getRecordingRetentionExpiresAt();
        if (expiresAt != null && Instant.now().isAfter(expiresAt)) {
            throw new AppException(
                    "LIV_RECORDING_EXPIRED",
                    "Recording retention window has expired",
                    HttpStatus.GONE);
        }
    }

    private int normalizedRetentionDays() {
        return recordingRetentionDays > 0 ? recordingRetentionDays : 30;
    }

    private long normalizedReplayUrlTtlMinutes() {
        return replayUrlTtlMinutes > 0 ? replayUrlTtlMinutes : 120L;
    }

    private String normalizedRetentionPolicy() {
        return StringUtils.hasText(recordingRetentionPolicy)
                ? recordingRetentionPolicy.trim()
                : "DELETE_AFTER_RETENTION";
    }

    private Map<String, Object> liveViewerAuditPayload(LivestreamSession session) {
        Map<String, Object> payload = baseSessionAuditPayload(session);
        payload.put("viewerMode", "LIVE");
        payload.put("livekitRoomId", session.getLivekitRoomId());
        return payload;
    }

    private Map<String, Object> recordingReadyAuditPayload(LivestreamSession session, String s3Key) {
        Map<String, Object> payload = baseSessionAuditPayload(session);
        payload.put("recordingKeySha256", HashUtils.sha256(s3Key));
        payload.put("retentionProof", true);
        return payload;
    }

    private Map<String, Object> replayUrlAuditPayload(
            LivestreamSession session, String s3Key, Instant urlExpiresAt, Duration ttl) {
        Map<String, Object> payload = baseSessionAuditPayload(session);
        payload.put("viewerMode", "REPLAY");
        payload.put("urlExpiresAt", urlExpiresAt.toString());
        payload.put("urlTtlSeconds", ttl.toSeconds());
        payload.put("recordingKeySha256", HashUtils.sha256(s3Key));
        return payload;
    }

    private Map<String, Object> baseSessionAuditPayload(LivestreamSession session) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("sessionId", session.getId());
        payload.put("tourId", session.getTourId());
        payload.put("operationPlanItemId", session.getOperationPlanItemId());
        payload.put("operationVehicleId", session.getOperationVehicleId());
        payload.put("checkpointId", session.getCheckpointId());
        payload.put("audienceScope", session.getAudienceScope() == null ? null : session.getAudienceScope().name());
        payload.put("status", session.getStatus() == null ? null : session.getStatus().name());
        putInstant(payload, "startedAt", session.getStartedAt());
        putInstant(payload, "endedAt", session.getEndedAt());
        putInstant(payload, "recordingReadyAt", session.getRecordingReadyAt());
        putInstant(payload, "recordingRetentionExpiresAt", session.getRecordingRetentionExpiresAt());
        payload.put("recordingRetentionDays", session.getRecordingRetentionDays());
        payload.put("recordingRetentionPolicy", session.getRecordingRetentionPolicy());
        return payload;
    }

    private void putInstant(Map<String, Object> payload, String key, Instant value) {
        if (value != null) {
            payload.put(key, value.toString());
        }
    }

    private void recordLivestreamAudit(
            LivestreamSession session, UUID actorAccountId, String action, Map<String, Object> payload) {
        jdbcTemplate.update("""
                INSERT INTO audit_logs
                    (id, domain, action, actor_account_id, target_id, target_type, payload, created_at)
                VALUES (?, 'LIVESTREAM', ?, ?, ?, 'LIVESTREAM_SESSION', ?::jsonb, now())
                """,
                UUID.randomUUID(),
                action,
                actorAccountId,
                session.getId(),
                toJson(payload));
    }

    private String toJson(Object value) {
        try {
            return JSON.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new AppException(
                    "LIV_AUDIT_PAYLOAD_INVALID",
                    "Unable to serialize livestream audit payload",
                    HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    private LivestreamSession resolveWatchableSession(UUID tourId, UUID userId, UUID sessionId) {
        LivestreamSession session;
        if (sessionId != null) {
            session = sessionRepository.findById(sessionId)
                    .orElseThrow(() -> new AppException(
                            "LIV-004", "Livestream session not found", HttpStatus.NOT_FOUND));
            if (!tourId.equals(session.getTourId())) {
                throw new AppException(
                        "LIV-004", "Session does not belong to this tour", HttpStatus.NOT_FOUND);
            }
        } else {
            List<LivestreamSession> watchable = sessionRepository
                    .findAllByTourIdAndStatusOrderByStartedAtDesc(tourId, LivestreamStatus.LIVE)
                    .stream()
                    .filter(s -> accessService.canWatchSession(userId, s))
                    .toList();
            if (watchable.isEmpty()) {
                throw new AppException(
                        "LIV-004", "No active livestream found for this tour", HttpStatus.NOT_FOUND);
            }
            if (watchable.size() > 1) {
                throw new AppException(
                        "LIV-010",
                        "Multiple active livestreams found — specify sessionId query parameter",
                        HttpStatus.BAD_REQUEST);
            }
            session = watchable.get(0);
        }

        if (session.getStatus() != LivestreamStatus.LIVE) {
            throw new AppException("LIV-004", "Livestream session is not active", HttpStatus.NOT_FOUND);
        }
        accessService.assertCanWatch(userId, session);
        return session;
    }

    private void saveAudienceVehicles(
            UUID sessionId,
            LivestreamAudienceScope scope,
            UUID broadcasterVehicleId,
            List<UUID> audienceVehicleIds) {
        if (scope != LivestreamAudienceScope.SELECTED_VEHICLES) {
            return;
        }
        Set<UUID> unique = audienceVehicleIds == null ? Set.of() : new HashSet<>(audienceVehicleIds);
        for (UUID vehicleId : unique) {
            LivestreamSessionAudience audience = new LivestreamSessionAudience();
            audience.setSessionId(sessionId);
            audience.setOperationVehicleId(vehicleId);
            audienceRepository.save(audience);
        }
    }

    private void publishLivestreamStartedEvent(LivestreamSession session, List<UUID> audienceVehicleIds) {
        String checkpointName = checkpointRepository.findById(session.getCheckpointId())
                .map(OperationCheckpoint::getName)
                .orElse(null);
        List<UUID> recipients = accessService.resolveNotificationRecipientAccountIds(session);
        LivestreamStartedEvent event = new LivestreamStartedEvent(
                session.getId(),
                session.getTourId(),
                session.getOperationVehicleId(),
                session.getCheckpointId(),
                session.getAudienceScope(),
                audienceVehicleIds == null ? List.of() : List.copyOf(audienceVehicleIds),
                recipients,
                session.getTitle(),
                checkpointName);
        kafkaEventPublisher.publishNotificationEvent("livestream.started", event);
        notifyParentsLivestreamStarted(session, event, recipients);
        log.info("[LivestreamService] Published livestream.started for session {} to {} parents",
                session.getId(), recipients.size());
    }

    private void notifyParentsLivestreamStarted(
            LivestreamSession session,
            LivestreamStartedEvent event,
            List<UUID> recipients) {
        if (recipients == null || recipients.isEmpty()) {
            return;
        }
        String checkpointLabel = StringUtils.hasText(event.checkpointName())
                ? event.checkpointName()
                : "điểm tham quan";
        String streamTitle = StringUtils.hasText(event.title()) ? event.title() : "Livestream tour";
        String body = streamTitle + " đang phát trực tiếp tại " + checkpointLabel + ".";
        String actionPath = "/tours/" + session.getTourId() + "/livestream?sessionId=" + session.getId();

        UUID notificationId = notificationService.createInApp(
                NotificationType.LIVESTREAM_STARTED,
                NotificationPriority.HIGH,
                NotificationCategory.ACTIVITY,
                "Livestream đã bắt đầu",
                body,
                session.getId(),
                "LIVESTREAM",
                Map.of(
                        "actionPath", actionPath,
                        "tourId", session.getTourId().toString(),
                        "sessionId", session.getId().toString(),
                        "mobileActionPath",
                        "/livestream/watch?tourId=" + session.getTourId() + "&sessionId=" + session.getId()),
                "livestream.started",
                new LinkedHashSet<>(recipients));
        log.info("[LivestreamService] Sent livestream in-app notification {} to {} parents",
                notificationId, recipients.size());
    }

    private ParentActiveLivestreamResponse mapParentActiveSession(LivestreamSession session) {
        String tourName = resolveTourName(session.getTourId());
        String checkpointName = checkpointRepository.findById(session.getCheckpointId())
                .map(OperationCheckpoint::getName)
                .orElse(null);
        String vehicleLabel = vehicleRepository.findById(session.getOperationVehicleId())
                .map(this::formatVehicleLabel)
                .orElse("Xe");
        return new ParentActiveLivestreamResponse(
                session.getId(),
                session.getTourId(),
                tourName,
                session.getOperationVehicleId(),
                vehicleLabel,
                session.getCheckpointId(),
                checkpointName,
                session.getAudienceScope(),
                session.getTitle(),
                session.getStartedAt());
    }

    private TourDisplayContext resolveTourDisplayContext(UUID tourId) {
        List<TourDisplayContext> rows = jdbcTemplate.query("""
                SELECT COALESCE(tp.name, 'Hoạt động trải nghiệm') AS tour_name,
                       sch.name AS school_name
                FROM operation_plans op
                JOIN bookings b ON b.id = op.booking_id
                LEFT JOIN tour_packages tp ON tp.id = b.tour_package_id
                LEFT JOIN schools sch ON sch.id = b.school_id
                WHERE op.id = ?
                LIMIT 1
                """,
                (rs, rowNum) -> new TourDisplayContext(
                        rs.getString("tour_name"),
                        rs.getString("school_name")),
                tourId);
        return rows.isEmpty()
                ? new TourDisplayContext("Chuyến đi", null)
                : rows.get(0);
    }

    private String resolveTourName(UUID tourId) {
        return resolveTourDisplayContext(tourId).tourName();
    }

    private String resolveGuideName(UUID guideAccountId) {
        if (guideAccountId == null) {
            return null;
        }
        return accountRepository.findById(guideAccountId)
                .map(Account::getFullName)
                .filter(name -> name != null && !name.isBlank())
                .orElse("Hướng dẫn viên");
    }

    private record TourDisplayContext(String tourName, String schoolName) {}

    private String formatVehicleLabel(OperationVehicle vehicle) {
        if (vehicle.getPlateNumber() != null && !vehicle.getPlateNumber().isBlank()) {
            return vehicle.getPlateNumber();
        }
        return vehicle.getVehicleType() != null ? vehicle.getVehicleType() : "Xe";
    }

    // ─────────────────────────────────────────────────────────────────────────
    // PRIVATE — LiveKit Twirp REST API Calls
    // ─────────────────────────────────────────────────────────────────────────

    private boolean isLiveKitRoomActive(String roomName) {
        return liveKitAdminClient.isRoomActive(roomName);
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
        TourDisplayContext tourContext = resolveTourDisplayContext(session.getTourId());
        String checkpointName = session.getCheckpointId() == null
                ? null
                : checkpointRepository.findById(session.getCheckpointId())
                        .map(OperationCheckpoint::getName)
                        .orElse(null);
        String vehicleLabel = session.getOperationVehicleId() == null
                ? null
                : vehicleRepository.findById(session.getOperationVehicleId())
                        .map(this::formatVehicleLabel)
                        .orElse(null);

        return new LivestreamSessionResponse(
                session.getId(),
                session.getTourId(),
                session.getOperationPlanItemId(),
                session.getGuideId(),
                session.getOperationVehicleId(),
                session.getCheckpointId(),
                session.getAudienceScope(),
                session.getTitle(),
                session.getDescription(),
                tourContext.tourName(),
                tourContext.schoolName(),
                resolveGuideName(session.getGuideId()),
                vehicleLabel,
                checkpointName,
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

    private record PlannedLivestreamItem(
            UUID id,
            UUID operationPlanId,
            UUID checkpointId,
            UUID operationVehicleId,
            String title,
            Instant plannedStart,
            Instant plannedEnd,
            LivestreamAudienceScope audienceScope,
            List<UUID> audienceVehicleIds) {
    }
}
