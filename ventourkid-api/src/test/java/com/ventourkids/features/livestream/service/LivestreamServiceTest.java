package com.ventourkids.features.livestream.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.livestream.config.LiveKitConfig;
import com.ventourkids.features.livestream.dto.LivestreamTokenResponse;
import com.ventourkids.features.livestream.dto.SendInteractionRequest;
import com.ventourkids.features.livestream.dto.StartLivestreamRequest;
import com.ventourkids.features.livestream.entity.InteractionType;
import com.ventourkids.features.livestream.entity.LivestreamSession;
import com.ventourkids.features.livestream.entity.LivestreamStatus;
import com.ventourkids.features.livestream.repository.LivestreamInteractionRepository;
import com.ventourkids.features.livestream.repository.LivestreamSessionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Unit test cho {@link LivestreamService} — theo TDD spec {@code KTBMS-MEDIA-TDD-001}.
 *
 * <p><b>Red Gate Protocol:</b> Mọi test phải xác nhận FAIL ({@code 🔴 RED}) trước khi
 * implement production code, rồi mới PASS ({@code 🟢 GREEN}) sau khi implement đúng.</p>
 *
 * <p><b>Test Data:</b> {@code SYNTHETIC} — không dùng PII thật.
 * Tenant: {@code fpt-edu} (QA environment).</p>
 *
 * <p><b>Note về dependency:</b> {@code LivestreamService} dùng {@link RestTemplate}
 * để gọi LiveKit Twirp REST API (thay vì Kotlin SDK để tránh Java interop issues).
 * Các test mock {@link RestTemplate} responses.</p>
 *
 * <p>Tham chiếu: {@code KTBMS-MEDIA-TDD-001} §4 Test Case Specification</p>
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("LivestreamService — Unit Tests (KTBMS-MEDIA-TDD-001)")
class LivestreamServiceTest {

    // ─── Props Isolation Boilerplate (CASE 2.0 — BẮT BUỘC) ──────────────────
    // Mỗi test dùng factory tạo fresh instance — tránh shared mutable state (AP-AI-002)

    private static final UUID TOUR_ID  = UUID.fromString("aaaaaaaa-0000-0000-0000-000000000001");
    private static final UUID GUIDE_ID = UUID.fromString("bbbbbbbb-0000-0000-0000-000000000002");
    private static final UUID USER_ID  = UUID.fromString("cccccccc-0000-0000-0000-000000000003");
    private static final UUID SESSION_ID = UUID.fromString("dddddddd-0000-0000-0000-000000000004");
    private static final String EGRESS_ID = "egress-test-001";

    /**
     * Factory tạo fresh {@link LivestreamSession} với status LIVE.
     *
     * <p>Oracle Source: KTBMS-MEDIA-IMP-001 §5.2 — Props Isolation Pattern</p>
     *
     * <p><b>Lưu ý:</b> {@code @PrePersist} callback không chạy trong unit test
     * (cần full Spring context), nên ID được gán thủ công bằng {@link ReflectionTestUtils}.</p>
     *
     * @return Phiên livestream đang LIVE gắn với {@code TOUR_ID} và {@code GUIDE_ID}.
     */
    private LivestreamSession makeLiveSession() {
        LivestreamSession s = new LivestreamSession();
        // @PrePersist không chạy trong unit test — gán ID thủ công
        ReflectionTestUtils.setField(s, "id", UUID.fromString("dddddddd-0000-0000-0000-000000000004"));
        s.setTourId(TOUR_ID);
        s.setGuideId(GUIDE_ID);
        s.setLivekitRoomId(TOUR_ID.toString());
        s.setEgressId(EGRESS_ID);
        s.setStatus(LivestreamStatus.LIVE);
        return s;
    }

    // ─── Mocks ───────────────────────────────────────────────────────────────

    @Mock private LivestreamSessionRepository sessionRepository;
    @Mock private LivestreamInteractionRepository interactionRepository;
    @Mock private LiveKitConfig liveKitConfig;
    @Mock private RestTemplate restTemplate;

    @InjectMocks
    private LivestreamService livestreamService;

    @BeforeEach
    void setUp() {
        // LiveKit API credentials — secret phải >= 32 ký tự cho HMAC-SHA256
        lenient().when(liveKitConfig.getApiKey()).thenReturn("devkey");
        lenient().when(liveKitConfig.getApiSecret()).thenReturn("devkeysecret12345678901234567890"); // 32 chars

        // Inject @Value fields không được inject bởi MockitoExtension
        ReflectionTestUtils.setField(livestreamService, "livekitServerUrl", "ws://localhost:7880");
        ReflectionTestUtils.setField(livestreamService, "awsAccessKey",    "test-aws-key");
        ReflectionTestUtils.setField(livestreamService, "awsSecretKey",    "test-aws-secret");
        ReflectionTestUtils.setField(livestreamService, "awsRegion",       "ap-southeast-1");
        ReflectionTestUtils.setField(livestreamService, "awsBucketName",   "test-bucket");
    }

    // ─────────────────────────────────────────────────────────────────────────
    // MEDIA-TC-001 — Guide tạo Livestream thành công
    // Condition Ref: TC-COND-001 | Oracle: ADR-LIV-001
    // ─────────────────────────────────────────────────────────────────────────
    @Nested
    @DisplayName("MEDIA-TC-001 — startLivestream()")
    class StartLivestreamTests {

        /**
         * Happy path: Guide tạo phiên thành công.
         *
         * <p>Expected: sessionId, token JWT không rỗng, wsUrl trả về.</p>
         */
        @Test
        @DisplayName("TC-001-HAPPY: Guide khởi tạo stream thành công → response chứa token JWT")
        void shouldReturnTokenWhenStartedSuccessfully() {
            // Arrange — Không có stream đang live
            when(sessionRepository.findFirstByTourIdAndGuideIdAndStatusOrderByStartedAtDesc(TOUR_ID, GUIDE_ID, LivestreamStatus.LIVE))
                    .thenReturn(Optional.empty());

            // Mock RestTemplate cho createRoom và startEgress (LiveKit Twirp REST calls)
            @SuppressWarnings("unchecked")
            ResponseEntity<Map> createRoomResp = ResponseEntity.ok(Map.of("name", TOUR_ID.toString()));
            @SuppressWarnings("unchecked")
            ResponseEntity<Map> egressResp     = ResponseEntity.ok(Map.of("egress_id", EGRESS_ID));

            when(restTemplate.postForEntity(anyString(), any(), eq(Map.class)))
                    .thenReturn(createRoomResp)  // 1st call = createRoom
                    .thenReturn(egressResp);     // 2nd call = startEgress

            // Mock sessionRepository.save()
            LivestreamSession saved = makeLiveSession();
            when(sessionRepository.save(any())).thenReturn(saved);

            // Act
            StartLivestreamRequest request = new StartLivestreamRequest(TOUR_ID, "Test Title", "Test Desc", null);
            LivestreamTokenResponse response = livestreamService.startLivestream(request, GUIDE_ID);

            // Assert — Oracle Source: ADR-LIV-001 "token phân tách quyền PUBLISH"
            assertThat(response).isNotNull();
            assertThat(response.sessionId()).isNotNull();
            assertThat(response.token()).isNotBlank();                    // JWT không rỗng
            assertThat(response.token().split("\\.")).hasSize(3);         // JWT = 3 phần: header.payload.sig
            assertThat(response.wsUrl()).isEqualTo("ws://localhost:7880");

            // Verify DB được lưu đúng state — bao gồm title và description
            verify(sessionRepository).save(argThat(s ->
                    s.getStatus() == LivestreamStatus.LIVE &&
                    TOUR_ID.equals(s.getTourId()) &&
                    GUIDE_ID.equals(s.getGuideId()) &&
                    "Test Title".equals(s.getTitle()) &&
                    "Test Desc".equals(s.getDescription())
            ));
        }

        /**
         * Error path: Tour đã có stream đang phát → ném LIV-003 409 Conflict.
         *
         * <p>Oracle Source: KTBMS-MEDIA-IMP-001 §10 — Error Code LIV-003</p>
         */
        @Test
        @DisplayName("TC-001-RESUME: Tour đã có stream active → Resume session thành công")
        void shouldResumeSessionWhenStreamAlreadyRunning() {
            // Arrange
            LivestreamSession existingSession = makeLiveSession();

            when(sessionRepository.findFirstByTourIdAndGuideIdAndStatusOrderByStartedAtDesc(TOUR_ID, GUIDE_ID, LivestreamStatus.LIVE))
                    .thenReturn(Optional.of(existingSession));

            @SuppressWarnings("unchecked")
            ResponseEntity<Map> listRoomsResp = ResponseEntity.ok(Map.of("rooms", List.of(Map.of("name", TOUR_ID.toString()))));
            when(restTemplate.postForEntity(anyString(), any(), eq(Map.class)))
                    .thenReturn(listRoomsResp);

            // Act
            StartLivestreamRequest request = new StartLivestreamRequest(TOUR_ID, "Test Title", "Test Desc", null);
            LivestreamTokenResponse response = livestreamService.startLivestream(request, GUIDE_ID);

            // Assert
            assertThat(response).isNotNull();
            assertThat(response.sessionId()).isEqualTo(SESSION_ID);
            assertThat(response.token()).isNotEmpty();

            // Đảm bảo không tạo phòng mới hay egress mới (chỉ gọi 1 lần cho ListRooms)
            verify(restTemplate, times(1)).postForEntity(anyString(), any(), eq(Map.class));
            verify(sessionRepository, never()).save(any());
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // MEDIA-TC-002 — Viewer lấy subscribe token thành công
    // Condition Ref: TC-COND-002 | Oracle: ADR-LIV-001
    // ─────────────────────────────────────────────────────────────────────────
    @Nested
    @DisplayName("MEDIA-TC-002 — getViewerToken()")
    class GetViewerTokenTests {

        /**
         * Happy path: Viewer lấy token khi có stream đang live.
         *
         * <p>Expected: token JWT hợp lệ không rỗng, wsUrl có giá trị.</p>
         */
        @Test
        @DisplayName("TC-002-HAPPY: Viewer lấy Subscribe Token thành công")
        void shouldReturnSubscribeTokenForViewer() {
            // Arrange
            LivestreamSession liveSession = makeLiveSession();
            when(sessionRepository.findFirstByTourIdAndStatusOrderByStartedAtDesc(TOUR_ID, LivestreamStatus.LIVE))
                    .thenReturn(Optional.of(liveSession));

            // Act
            LivestreamTokenResponse response = livestreamService.getViewerToken(TOUR_ID, USER_ID);

            // Assert — Oracle Source: ADR-LIV-001 "token phân tách quyền SUBSCRIBE"
            assertThat(response).isNotNull();
            assertThat(response.token()).isNotBlank();
            assertThat(response.token().split("\\.")).hasSize(3); // valid JWT
            assertThat(response.wsUrl()).isEqualTo("ws://localhost:7880");

            // Không tương tác với RestTemplate (chỉ tạo token, không gọi LiveKit API)
            verifyNoInteractions(restTemplate);
        }

        /**
         * Error path: Không có stream đang live → ném LIV-004 Not Found.
         *
         * <p>Oracle Source: KTBMS-MEDIA-IMP-001 §10 — Error Code LIV-004</p>
         */
        @Test
        @DisplayName("TC-002-ERR01: Không có stream đang live → LIV-004 Not Found")
        void shouldThrowNotFoundWhenNoActiveStream() {
            // Arrange
            when(sessionRepository.findFirstByTourIdAndStatusOrderByStartedAtDesc(TOUR_ID, LivestreamStatus.LIVE))
                    .thenReturn(Optional.empty());

            // Act & Assert
            assertThatThrownBy(() -> livestreamService.getViewerToken(TOUR_ID, USER_ID))
                    .isInstanceOf(AppException.class)
                    .extracting("code")
                    .isEqualTo("LIV-004");
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // MEDIA-TC-003 — Webhook cập nhật S3 URL thành công
    // Condition Ref: TC-COND-003 | Oracle: ADR-LIV-002
    // ─────────────────────────────────────────────────────────────────────────
    @Nested
    @DisplayName("MEDIA-TC-003 — handleEgressEndedWebhook()")
    class HandleEgressWebhookTests {

        /**
         * Happy path: Webhook hợp lệ → DB cập nhật s3Url và status = ENDED.
         *
         * <p>Oracle Source: ADR-LIV-002 "s3Url được cập nhật bất đồng bộ qua Webhook"</p>
         */
        @Test
        @DisplayName("TC-003-HAPPY: Egress ended → DB cập nhật s3Url và status ENDED")
        void shouldUpdateS3UrlOnEgressEnded() {
            // Arrange
            String s3Url = "recordings/tour-001/1719820000.mp4";
            LivestreamSession liveSession = makeLiveSession(); // status = LIVE

            when(sessionRepository.findByEgressId(EGRESS_ID))
                    .thenReturn(Optional.of(liveSession));
            when(sessionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            // Act
            livestreamService.handleEgressEndedWebhook(EGRESS_ID, s3Url);

            // Assert — Oracle Source: ADR-LIV-002
            verify(sessionRepository).save(argThat(s -> {
                assertThat(s.getS3Url()).isEqualTo(s3Url);
                assertThat(s.getStatus()).isEqualTo(LivestreamStatus.ENDED);
                assertThat(s.getEndedAt()).isNotNull();
                return true;
            }));
        }

        /**
         * Edge case: Egress ID không tồn tại trong DB → không xảy ra side effect nào.
         *
         * <p>Đảm bảo Webhook handler an toàn khi nhận event lạ từ LiveKit.</p>
         */
        @Test
        @DisplayName("TC-003-EDGE: Egress ID không tồn tại → không cập nhật DB")
        void shouldDoNothingWhenEgressNotFound() {
            // Arrange
            when(sessionRepository.findByEgressId(anyString())).thenReturn(Optional.empty());

            // Act — không ném exception
            livestreamService.handleEgressEndedWebhook("unknown-egress", "some-url");

            // Assert — không lưu gì vào DB
            verify(sessionRepository, never()).save(any());
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // SECURITY TC — Unauthorized stop
    // ─────────────────────────────────────────────────────────────────────────
    @Nested
    @DisplayName("SECURITY — stopLivestream() Authorization")
    class StopLivestreamSecurityTests {

        /**
         * Security test: Guide khác không thể dừng stream của người khác → LIV-004 Not Found.
         */
        @Test
        @DisplayName("SEC-001: Guide khác cố dừng stream → LIV-004 Not Found")
        void shouldForbidOtherGuideFromStopping() {
            // Arrange
            UUID anotherGuideId = UUID.randomUUID();
            // Since the query includes guideId, it will return empty if it's not their stream
            when(sessionRepository.findFirstByTourIdAndGuideIdAndStatusOrderByStartedAtDesc(TOUR_ID, anotherGuideId, LivestreamStatus.LIVE))
                    .thenReturn(Optional.empty());

            // Act & Assert
            assertThatThrownBy(() -> livestreamService.stopLivestream(TOUR_ID, anotherGuideId))
                    .isInstanceOf(AppException.class)
                    .extracting("code")
                    .isEqualTo("LIV-004");

            // Không xóa phòng và không lưu DB
            verifyNoInteractions(restTemplate);
            verify(sessionRepository, never()).save(any());
        }
    }
}
