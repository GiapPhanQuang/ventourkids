package com.ventourkids.features.livestream.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.livestream.config.LiveKitConfig;
import com.ventourkids.features.livestream.dto.LivestreamTokenResponse;
import com.ventourkids.features.livestream.dto.ReplayUrlResponse;
import com.ventourkids.features.livestream.dto.StartLivestreamRequest;
import com.ventourkids.features.livestream.entity.LivestreamAudienceScope;
import com.ventourkids.features.livestream.entity.LivestreamSession;
import com.ventourkids.features.livestream.entity.LivestreamStatus;
import com.ventourkids.features.livestream.repository.LivestreamSessionAudienceRepository;
import com.ventourkids.features.livestream.repository.LivestreamSessionRepository;
import com.ventourkids.integration.kafka.KafkaEventPublisher;
import com.ventourkids.features.notification.service.NotificationService;
import com.ventourkids.features.tracking.service.CheckpointProgressService;
import com.ventourkids.management.operationplan.repository.OperationCheckpointRepository;
import com.ventourkids.management.operationplan.repository.OperationPlanItemRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import com.ventourkids.management.operationplan.entity.OperationPlanItem;
import com.ventourkids.features.identity.repository.AccountRepository;
import com.ventourkids.features.identity.repository.TourGuideProfileRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("LivestreamService — Unit Tests")
class LivestreamServiceTest {

    private static final UUID TOUR_ID = UUID.fromString("aaaaaaaa-0000-0000-0000-000000000001");
    private static final UUID GUIDE_ID = UUID.fromString("bbbbbbbb-0000-0000-0000-000000000002");
    private static final UUID USER_ID = UUID.fromString("cccccccc-0000-0000-0000-000000000003");
    private static final UUID VEHICLE_ID = UUID.fromString("eeeeeeee-0000-0000-0000-000000000005");
    private static final UUID CHECKPOINT_ID = UUID.fromString("ffffffff-0000-0000-0000-000000000006");
    private static final UUID PLAN_ITEM_ID = UUID.fromString("11111111-0000-0000-0000-000000000007");
    private static final String EGRESS_ID = "EG_test_001";

    private LivestreamSession makeLiveSession() {
        LivestreamSession s = new LivestreamSession();
        ReflectionTestUtils.setField(s, "id", UUID.fromString("dddddddd-0000-0000-0000-000000000004"));
        s.setTourId(TOUR_ID);
        s.setGuideId(GUIDE_ID);
        s.setOperationVehicleId(VEHICLE_ID);
        s.setCheckpointId(CHECKPOINT_ID);
        s.setOperationPlanItemId(PLAN_ITEM_ID);
        s.setAudienceScope(LivestreamAudienceScope.VEHICLE);
        s.setLivekitRoomId(TOUR_ID.toString());
        s.setEgressId(EGRESS_ID);
        s.setStatus(LivestreamStatus.LIVE);
        return s;
    }

    private StartLivestreamRequest startRequest() {
        return new StartLivestreamRequest(
                PLAN_ITEM_ID, TOUR_ID, VEHICLE_ID, CHECKPOINT_ID, LivestreamAudienceScope.VEHICLE,
                null, "Test Title", "Test Desc", null);
    }

    @Mock private LivestreamSessionRepository sessionRepository;
    @Mock private LivestreamSessionAudienceRepository audienceRepository;
    @Mock private LiveKitConfig liveKitConfig;
    @Mock private LiveKitAdminClient liveKitAdminClient;
    @Mock private LivestreamAccessService accessService;
    @Mock private OperationCheckpointRepository checkpointRepository;
    @Mock private OperationPlanItemRepository planItemRepository;
    @Mock private OperationVehicleRepository vehicleRepository;
    @Mock private TourGuideProfileRepository tourGuideProfileRepository;
    @Mock private AccountRepository accountRepository;
    @Mock private KafkaEventPublisher kafkaEventPublisher;
    @Mock private NotificationService notificationService;
    @Mock private JdbcTemplate jdbcTemplate;
    @Mock private CheckpointProgressService checkpointProgressService;
    @Mock private com.ventourkids.features.media.service.TourMediaService tourMediaService;

    @InjectMocks
    private LivestreamService livestreamService;

    @BeforeEach
    void setUp() {
        lenient().when(liveKitConfig.getApiKey()).thenReturn("devkey");
        lenient().when(liveKitConfig.getApiSecret()).thenReturn("devkeysecret12345678901234567890");
        lenient().when(liveKitAdminClient.getServerUrl()).thenReturn("ws://localhost:7880");

        ReflectionTestUtils.setField(livestreamService, "awsAccessKey", "test-aws-key");
        ReflectionTestUtils.setField(livestreamService, "awsSecretKey", "test-aws-secret");
        ReflectionTestUtils.setField(livestreamService, "awsRegion", "ap-southeast-1");
        ReflectionTestUtils.setField(livestreamService, "awsBucketName", "test-bucket");
        ReflectionTestUtils.setField(livestreamService, "recordingRetentionDays", 30);
        ReflectionTestUtils.setField(livestreamService, "recordingRetentionPolicy", "DELETE_AFTER_RETENTION");
        ReflectionTestUtils.setField(livestreamService, "replayUrlTtlMinutes", 120L);

        lenient().doNothing().when(accessService).assertCanStartGuide(any(), any(), any());
        lenient().doNothing().when(accessService).validateCheckpointOnTour(any(), any());
        lenient().doNothing().when(accessService).validateAudienceVehicles(any(), any(), any(), any());
        lenient().doNothing().when(accessService).assertCanWatch(any(), any());
        lenient().doNothing().when(accessService).assertCanWatchReplay(any(), any());
        lenient().doNothing().when(checkpointProgressService)
                .assertCheckpointActionsOpen(any(), any(), any());
        lenient().when(accessService.canWatchSession(any(), any())).thenReturn(true);
        lenient().when(accessService.canWatchReplay(any(), any())).thenReturn(true);
        lenient().when(accessService.resolveNotificationRecipientAccountIds(any())).thenReturn(List.of());
        OperationPlanItem planItem = new OperationPlanItem();
        planItem.setId(PLAN_ITEM_ID);
        planItem.setOperationPlanId(TOUR_ID);
        planItem.setItemKind("LIVESTREAM");
        planItem.setAnchorCheckpointId(CHECKPOINT_ID);
        planItem.setOperationVehicleId(VEHICLE_ID);
        planItem.setTitle("Test Title");
        planItem.setLivestreamConfig("{\"audienceScope\":\"VEHICLE\",\"audienceVehicleIds\":[]}");
        lenient().when(planItemRepository.findById(PLAN_ITEM_ID)).thenReturn(Optional.of(planItem));
        lenient().when(jdbcTemplate.queryForObject(anyString(), eq(String.class), any()))
                .thenReturn("READY");
    }

    @Nested
    @DisplayName("startLivestream()")
    class StartLivestreamTests {

        @Test
        @DisplayName("Guide khởi tạo stream thành công")
        void shouldReturnTokenWhenStartedSuccessfully() {
            when(sessionRepository.findFirstByTourIdAndOperationVehicleIdAndStatusOrderByStartedAtDesc(
                    TOUR_ID, VEHICLE_ID, LivestreamStatus.LIVE)).thenReturn(Optional.empty());
            when(sessionRepository.existsByTourIdAndOperationVehicleIdAndStatus(
                    TOUR_ID, VEHICLE_ID, LivestreamStatus.LIVE)).thenReturn(false);
            doNothing().when(liveKitAdminClient).createRoom(anyString());
            when(liveKitAdminClient.startRoomCompositeEgress(
                    anyString(), anyString(), anyString(), anyString(), anyString(), anyString()))
                    .thenReturn(EGRESS_ID);

            LivestreamSession saved = makeLiveSession();
            when(sessionRepository.save(any())).thenReturn(saved);

            LivestreamTokenResponse response = livestreamService.startLivestream(startRequest(), GUIDE_ID);

            assertThat(response).isNotNull();
            assertThat(response.sessionId()).isNotNull();
            assertThat(response.token()).isNotBlank();
            assertThat(response.wsUrl()).isEqualTo("ws://localhost:7880");

            verify(sessionRepository).save(argThat(s ->
                    s.getStatus() == LivestreamStatus.LIVE
                            && TOUR_ID.equals(s.getTourId())
                            && PLAN_ITEM_ID.equals(s.getOperationPlanItemId())
                            && VEHICLE_ID.equals(s.getOperationVehicleId())
                            && CHECKPOINT_ID.equals(s.getCheckpointId())
                            && LivestreamAudienceScope.VEHICLE == s.getAudienceScope()
                            && EGRESS_ID.equals(s.getEgressId())
                            && s.getS3Url() == null));
            verify(kafkaEventPublisher).publishNotificationEvent(eq("livestream.started"), any());
        }

        @Test
        @DisplayName("Resume khi room còn sống")
        void shouldResumeWhenStreamAlreadyRunning() {
            LivestreamSession liveSession = makeLiveSession();
            when(sessionRepository.findFirstByTourIdAndOperationVehicleIdAndStatusOrderByStartedAtDesc(
                    TOUR_ID, VEHICLE_ID, LivestreamStatus.LIVE)).thenReturn(Optional.of(liveSession));
            when(liveKitAdminClient.isRoomActive(liveSession.getLivekitRoomId())).thenReturn(true);

            LivestreamTokenResponse response = livestreamService.startLivestream(startRequest(), GUIDE_ID);

            assertThat(response.sessionId()).isEqualTo(liveSession.getId());
            verify(liveKitAdminClient, never()).createRoom(anyString());
            verify(sessionRepository, never()).save(any());
        }
    }

    @Nested
    @DisplayName("getViewerToken()")
    class GetViewerTokenTests {

        @Test
        @DisplayName("Viewer lấy token theo sessionId")
        void shouldReturnSubscribeTokenForViewer() {
            LivestreamSession liveSession = makeLiveSession();
            when(sessionRepository.findById(liveSession.getId())).thenReturn(Optional.of(liveSession));

            LivestreamTokenResponse response = livestreamService.getViewerToken(
                    TOUR_ID, USER_ID, liveSession.getId());

            assertThat(response.token()).isNotBlank();
            verify(accessService).assertCanWatch(USER_ID, liveSession);
            verify(jdbcTemplate).update(contains("INSERT INTO audit_logs"),
                    any(), eq("VIEWER_TOKEN_ISSUED"), eq(USER_ID), eq(liveSession.getId()), contains("\"viewerMode\":\"LIVE\""));
        }

        @Test
        @DisplayName("Không có stream active → LIV-004")
        void shouldThrowNotFoundWhenNoActiveStream() {
            when(sessionRepository.findAllByTourIdAndStatusOrderByStartedAtDesc(TOUR_ID, LivestreamStatus.LIVE))
                    .thenReturn(List.of());

            assertThatThrownBy(() -> livestreamService.getViewerToken(TOUR_ID, USER_ID, null))
                    .isInstanceOf(AppException.class)
                    .extracting("code")
                    .isEqualTo("LIV-004");
        }
    }

    @Nested
    @DisplayName("handleEgressEndedWebhook()")
    class HandleEgressWebhookTests {

        @Test
        @DisplayName("Egress ended → cập nhật s3Url")
        void shouldUpdateS3UrlOnEgressEnded() {
            String s3Url = "recordings/tour-001/1719820000.mp4";
            LivestreamSession liveSession = makeLiveSession();
            when(sessionRepository.findByEgressId(EGRESS_ID)).thenReturn(Optional.of(liveSession));
            when(sessionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            livestreamService.handleEgressEndedWebhook(EGRESS_ID, s3Url);

            verify(sessionRepository).save(argThat(s ->
                    s.getS3Url().equals(s3Url)
                            && s.getStatus() == LivestreamStatus.ENDED
                            && s.getRecordingReadyAt() != null
                            && s.getRecordingRetentionExpiresAt() != null
                            && Integer.valueOf(30).equals(s.getRecordingRetentionDays())
                            && "DELETE_AFTER_RETENTION".equals(s.getRecordingRetentionPolicy())));
            verify(tourMediaService).publishLivestreamRecording(
                    eq(TOUR_ID),
                    eq(liveSession.getId()),
                    eq(GUIDE_ID),
                    eq(CHECKPOINT_ID),
                    isNull(),
                    eq(s3Url),
                    any(),
                    isNull());
            verify(jdbcTemplate).update(contains("INSERT INTO audit_logs"),
                    any(), eq("RECORDING_READY"), eq(GUIDE_ID), eq(liveSession.getId()), contains("\"retentionProof\":true"));
        }

        @Test
        @DisplayName("Egress ended với full S3 URI → lưu object key chuẩn")
        void shouldNormalizeS3UriOnEgressEnded() {
            String s3Url = "s3://test-bucket/recordings/tour-001/1719820000.mp4";
            LivestreamSession liveSession = makeLiveSession();
            when(sessionRepository.findByEgressId(EGRESS_ID)).thenReturn(Optional.of(liveSession));
            when(sessionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            livestreamService.handleEgressEndedWebhook(EGRESS_ID, s3Url);

            verify(sessionRepository).save(argThat(s ->
                    s.getS3Url().equals("recordings/tour-001/1719820000.mp4")));
        }

        @Test
        @DisplayName("Egress ended không khớp egressId → fallback theo room name")
        void shouldUpdateS3UrlUsingRoomFallback() {
            String s3Url = "https://test-bucket.s3.ap-southeast-1.amazonaws.com/recordings/tour-001/1719820000.mp4";
            LivestreamSession liveSession = makeLiveSession();
            when(sessionRepository.findByEgressId("EG_other")).thenReturn(Optional.empty());
            when(sessionRepository.findByLivekitRoomId(TOUR_ID.toString())).thenReturn(Optional.of(liveSession));
            when(sessionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            livestreamService.handleEgressEndedWebhook("EG_other", s3Url, TOUR_ID.toString());

            verify(sessionRepository).save(argThat(s ->
                    s.getS3Url().equals("recordings/tour-001/1719820000.mp4")
                            && "EG_other".equals(s.getEgressId())));
        }
    }

    @Nested
    @DisplayName("getReplayPresignedUrl()")
    class GetReplayPresignedUrlTests {

        @Test
        @DisplayName("Replay URL có audit và retention metadata")
        void shouldReturnReplayUrlWithAuditAndRetentionMetadata() {
            LivestreamSession session = makeLiveSession();
            session.setStatus(LivestreamStatus.ENDED);
            session.setS3Url("recordings/tour-001/1719820000.mp4");
            session.setStartedAt(Instant.parse("2026-07-30T08:00:00Z"));
            session.setEndedAt(Instant.parse("2026-07-30T08:10:00Z"));
            session.setRecordingReadyAt(Instant.parse("2026-07-30T08:11:00Z"));
            session.setRecordingRetentionExpiresAt(Instant.parse("2026-08-29T08:11:00Z"));
            session.setRecordingRetentionDays(30);
            session.setRecordingRetentionPolicy("DELETE_AFTER_RETENTION");
            when(sessionRepository.findById(session.getId())).thenReturn(Optional.of(session));

            ReplayUrlResponse response = livestreamService.getReplayPresignedUrl(session.getId(), USER_ID);

            assertThat(response.presignedUrl()).contains("X-Amz-Signature");
            assertThat(response.durationSeconds()).isEqualTo(600L);
            assertThat(response.recordingReadyAt()).isEqualTo(session.getRecordingReadyAt());
            assertThat(response.recordingRetentionExpiresAt()).isEqualTo(session.getRecordingRetentionExpiresAt());
            verify(accessService).assertCanWatchReplay(USER_ID, session);
            verify(jdbcTemplate).update(contains("INSERT INTO audit_logs"),
                    any(), eq("REPLAY_URL_ISSUED"), eq(USER_ID), eq(session.getId()), contains("\"viewerMode\":\"REPLAY\""));
        }

        @Test
        @DisplayName("Replay hết hạn retention → LIV_RECORDING_EXPIRED")
        void shouldRejectReplayAfterRetentionWindow() {
            LivestreamSession session = makeLiveSession();
            session.setStatus(LivestreamStatus.ENDED);
            session.setS3Url("recordings/tour-001/1719820000.mp4");
            session.setRecordingRetentionExpiresAt(Instant.parse("2020-01-01T00:00:00Z"));
            when(sessionRepository.findById(session.getId())).thenReturn(Optional.of(session));

            assertThatThrownBy(() -> livestreamService.getReplayPresignedUrl(session.getId(), USER_ID))
                    .isInstanceOf(AppException.class)
                    .extracting("code")
                    .isEqualTo("LIV_RECORDING_EXPIRED");
        }
    }

    @Nested
    @DisplayName("stopLivestream()")
    class StopLivestreamSecurityTests {

        @Test
        @DisplayName("Guide khác không dừng được stream → LIV-004")
        void shouldForbidOtherGuideFromStopping() {
            UUID anotherGuideId = UUID.randomUUID();
            when(sessionRepository.findFirstByTourIdAndGuideIdAndStatusOrderByStartedAtDesc(
                    TOUR_ID, anotherGuideId, LivestreamStatus.LIVE)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> livestreamService.stopLivestream(TOUR_ID, anotherGuideId))
                    .isInstanceOf(AppException.class)
                    .extracting("code")
                    .isEqualTo("LIV-004");
        }
    }
}
