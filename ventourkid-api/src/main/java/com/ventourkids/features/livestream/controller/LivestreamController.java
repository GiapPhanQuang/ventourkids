package com.ventourkids.features.livestream.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.livestream.dto.*;
import com.ventourkids.features.livestream.service.LivestreamService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;
import java.util.UUID;

/**
 * REST Controller xử lý các API của module Livestream.
 *
 * <p>Base path: {@code /api/v1/livestreams}</p>
 *
 * <p>Phân quyền theo {@code KTBMS-MEDIA-IMP-001} §16 Authorization Matrix:
 * <ul>
 *   <li>Tour Guide — có thể Start/Stop livestream.</li>
 *   <li>Parent, Teacher, Observer, Admin, Tour Manager — có thể Watch và gửi tương tác.</li>
 * </ul>
 *
 * <p>Tham chiếu: {@code KTBMS-MEDIA-IMP-001} §9 API Specification</p>
 */
@Tag(name = "Livestream", description = "API quản lý Livestream Tour — Start, Watch, Interact, Stop")
@RestController
@RequestMapping("/api/v1/livestreams")
public class LivestreamController {

    private final LivestreamService livestreamService;

    /**
     * Constructor injection.
     *
     * @param livestreamService Service xử lý nghiệp vụ livestream.
     */
    public LivestreamController(LivestreamService livestreamService) {
        this.livestreamService = livestreamService;
    }

    /**
     * Khởi tạo phiên Livestream — chỉ dành cho Tour Guide.
     *
     * <p>Tạo phòng LiveKit, bắt đầu Egress recording ra S3, và trả về
     * Access Token với quyền publish media để SDK mobile kết nối phát sóng.</p>
     *
     * <p><b>Required role:</b> {@code TOUR_GUIDE}</p>
     * <p><b>Error codes:</b>
     * <ul>
     *   <li>{@code LIV-003 409} — Tour đang có stream khác đang phát.</li>
     *   <li>{@code LIV-005 500} — LiveKit Server không phản hồi.</li>
     * </ul>
     *
     * @param request        Body chứa {@code tourId}.
     * @param userDetails    Principal từ Spring Security JWT.
     * @return Token JWT của LiveKit và URL WebSocket.
     */
    @Operation(summary = "Tour Guide khởi tạo Livestream",
               description = "Tạo phòng LiveKit + bắt đầu ghi hình S3. Trả về token publish.")
    @GetMapping("/guides/setup-options")
    public ApiResponse<GuideLivestreamSetupOptionsResponse> getGuideSetupOptions(
            @RequestParam UUID tourId,
            @RequestParam(required = false) UUID planItemId,
            Principal principal) {
        UUID guideId = UUID.fromString(principal.getName());
        GuideLivestreamSetupOptionsResponse options =
                livestreamService.getGuideSetupOptions(tourId, guideId, planItemId);
        return ApiResponse.success("Guide livestream setup options", options);
    }

    @PostMapping("/start")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<LivestreamTokenResponse> startLivestream(
            @Valid @RequestBody StartLivestreamRequest request,
            Principal principal) {

        UUID guideId = UUID.fromString(principal.getName());
        LivestreamTokenResponse response = livestreamService.startLivestream(request, guideId);
        return ApiResponse.success("Livestream started successfully", response);
    }

    /**
     * Dừng phiên Livestream đang phát — chỉ Guide tạo phiên mới được phép dừng.
     *
     * <p>Đóng phòng LiveKit, LiveKit Egress tự động hoàn thành và upload file lên S3.
     * S3 URL sẽ được cập nhật bởi Webhook sau đó.</p>
     *
     * <p><b>Required role:</b> {@code TOUR_GUIDE}</p>
     * <p><b>Error codes:</b>
     * <ul>
     *   <li>{@code LIV-004 404} — Không tìm thấy phiên đang phát cho tour này.</li>
     *   <li>{@code LIV-006 403} — Guide không phải người tạo phiên.</li>
     * </ul>
     *
     * @param tourId      UUID của tour cần dừng stream.
     * @param userDetails Principal từ Spring Security JWT.
     * @return Phản hồi thành công không có data.
     */
    @Operation(summary = "Tour Guide dừng Livestream",
               description = "Đóng phòng LiveKit. S3 URL sẽ được cập nhật bởi Webhook.")
    @PostMapping("/{tourId}/stop")
    public ApiResponse<Void> stopLivestream(
            @Parameter(description = "UUID của tour") @PathVariable UUID tourId,
            Principal principal) {

        UUID guideId = UUID.fromString(principal.getName());
        livestreamService.stopLivestream(tourId, guideId);
        return ApiResponse.success("Livestream stopped successfully");
    }

    /**
     * Lấy Access Token để Viewer xem Livestream.
     *
     * <p>Trả về JWT với quyền subscribe (chỉ nhận media, không gửi).
     * Client dùng token này để kết nối LiveKit SDK trên web/mobile và xem stream.</p>
     *
     * <p><b>Required role:</b> {@code PARENT, TEACHER, OBSERVER, ADMIN, TOUR_MANAGER}</p>
     * <p><b>Error codes:</b>
     * <ul>
     *   <li>{@code LIV-004 404} — Tour không có stream đang phát.</li>
     *   <li>{@code LIV-002 403} — (Reserved) Viewer chưa được cấp quyền xem.</li>
     * </ul>
     *
     * @param tourId      UUID của tour muốn xem.
     * @param userDetails Principal từ Spring Security JWT.
     * @return Token JWT của LiveKit và wsUrl.
     */
    @Operation(summary = "Lấy token xem Livestream (Viewer)",
               description = "Trả về Subscribe Token để SDK kết nối vào phòng xem stream.")
    @GetMapping("/{tourId}/watch")
    public ApiResponse<LivestreamTokenResponse> watchLivestream(
            @Parameter(description = "UUID của tour") @PathVariable UUID tourId,
            @Parameter(description = "UUID phiên livestream (bắt buộc khi có nhiều luồng)")
            @RequestParam(required = false) UUID sessionId,
            Principal principal) {

        UUID userId = UUID.fromString(principal.getName());
        LivestreamTokenResponse response = livestreamService.getViewerToken(tourId, userId, sessionId);
        return ApiResponse.success("Viewer token generated", response);
    }

    /**
     * Lấy danh sách các phiên Livestream đang phát.
     *
     * <p>Dành cho trang Live Operations của Admin/Tour Manager.</p>
     *
     * @return Danh sách các phiên đang LIVE.
     */
    @Operation(summary = "Lấy danh sách Livestream đang phát",
               description = "Trả về danh sách các session có trạng thái LIVE.")
    @GetMapping("/active")
    public ApiResponse<List<LivestreamSessionResponse>> getActiveLivestreamSessions(
            @RequestParam(required = false) UUID tourId,
            Principal principal) {
        UUID accountId = principal != null ? UUID.fromString(principal.getName()) : null;
        List<LivestreamSessionResponse> activeSessions = livestreamService.getActiveSessions(tourId, accountId);
        return ApiResponse.success("Active sessions retrieved", activeSessions);
    }

    /**
     * Lấy thông tin tóm tắt phiên Livestream đang phát của một tour.
     *
     * <p>Trả về trạng thái, số viewer, và metadata của phiên.
     * Không bao gồm thông tin nội bộ (egressId).</p>
     *
     * @param tourId      UUID của tour cần xem thông tin.
     * @param userDetails Principal từ Spring Security JWT.
     * @return {@link LivestreamSessionResponse} thông tin phiên.
     */
    @Operation(summary = "Xem thông tin phiên Livestream",
               description = "Trả về trạng thái, số viewer, và metadata của luồng đang phát.")
    @GetMapping("/{tourId}/session")
    public ApiResponse<LivestreamSessionResponse> getSessionInfo(
            @Parameter(description = "UUID của tour") @PathVariable UUID tourId,
            @Parameter(description = "UUID phiên livestream (khi tour có nhiều luồng LIVE)")
            @RequestParam(required = false) UUID sessionId,
            Principal principal) {

        LivestreamSessionResponse response = livestreamService.getSessionInfo(
                tourId, sessionId, UUID.fromString(principal.getName()));
        return ApiResponse.success("Session info retrieved", response);
    }

    /**
     * Gửi tương tác (chat hoặc reaction) vào phiên livestream.
     *
     * <p>Bất kỳ Authenticated User nào đang tham gia phòng đều có thể gửi tương tác.
     * Rate limit: 300 requests/phút (xem §9.1).</p>
     *
     * @param request     Body chứa {@code sessionId}, {@code type}, {@code payload}.
     * @param userDetails Principal từ Spring Security JWT.
     * @return Tương tác đã lưu thành công.
     */
    @Operation(summary = "Gửi chat/reaction trong phòng Livestream",
               description = "Lưu tương tác vào DB. Frontend hiển thị realtime qua WebSocket SDK.")
    @PostMapping("/interactions")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<LivestreamInteractionResponse> sendInteraction(
            @Valid @RequestBody SendInteractionRequest request,
            Principal principal) {

        UUID userId = UUID.fromString(principal.getName());
        LivestreamInteractionResponse response = livestreamService.sendInteraction(request, userId);
        return ApiResponse.success("Interaction sent", response);
    }

    /**
     * Lấy lịch sử tương tác trong một phiên livestream (phân trang).
     *
     * <p>Mặc định sắp xếp theo {@code created_at DESC} (mới nhất trước),
     * page size mặc định 50 bản ghi.</p>
     *
     * @param sessionId UUID của phiên livestream.
     * @param pageable  Phân trang — tự động bind từ query params {@code ?page=0&size=50}.
     * @param userDetails Principal từ Spring Security JWT.
     * @return Trang kết quả tương tác.
     */
    @Operation(summary = "Lịch sử tương tác trong phiên Livestream",
               description = "Phân trang, sắp xếp mới nhất trước. Dùng để load thêm tin nhắn.")
    @GetMapping("/sessions/{sessionId}/interactions")
    public ApiResponse<Page<LivestreamInteractionResponse>> getInteractions(
            @Parameter(description = "UUID của phiên livestream") @PathVariable UUID sessionId,
            @PageableDefault(size = 50, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable,
            Principal principal) {

        Page<LivestreamInteractionResponse> page = livestreamService.getInteractions(sessionId, pageable);
        return ApiResponse.success("Interactions retrieved", page);
    }

    /**
     * Lấy N phiên ENDED có recording mới nhất — toàn platform.
     * Dùng cho panel "Video đã lưu" trong Live Operations dashboard.
     *
     * @param limit Số lượng tối đa (mặc định 10, tối đa 50).
     * @return Danh sách phiên có recording, mới nhất trước.
     */
    @Operation(summary = "Danh sách video đã lưu gần đây (toàn platform)",
               description = "Trả về N session ENDED có s3Url mới nhất. Dùng cho dashboard panel.")
    @GetMapping("/replays/recent")
    public ApiResponse<List<ReplaySessionResponse>> getRecentReplays(
            @RequestParam(defaultValue = "10") int limit) {
        int safeLimit = Math.min(limit, 50);
        List<ReplaySessionResponse> sessions = livestreamService.getRecentReplays(safeLimit);
        return ApiResponse.success("Recent replays retrieved", sessions);
    }

    /**
     * Lấy danh sách các phiên livestream đã kết thúc của một tour (VOD Replay).
     *
     * <p>Dùng cho trang lịch sử replay — hiển thị card từng phiên đã ghi hình.</p>
     *
     * @param tourId UUID của tour cần tra cứu.
     * @return Danh sách phiên ENDED sắp xếp mới nhất trước.
     */
    @Operation(summary = "Danh sách replay (VOD) của một tour",
               description = "Trả về các session ENDED có recording. Dùng cho trang lịch sử replay.")
    @GetMapping("/{tourId}/replays")
    public ApiResponse<List<ReplaySessionResponse>> getReplaySessions(
            @Parameter(description = "UUID của tour") @PathVariable UUID tourId,
            Principal principal) {

        UUID accountId = UUID.fromString(principal.getName());
        List<ReplaySessionResponse> sessions = livestreamService.getReplaySessions(tourId, accountId);
        return ApiResponse.success("Replay sessions retrieved", sessions);
    }

    /**
     * Sinh presigned S3 URL để phát video replay của một phiên livestream.
     *
     * <p>URL có hiệu lực trong 2 giờ. Frontend nên tự-refresh trước khi hết hạn.</p>
     *
     * @param sessionId UUID của phiên cần lấy URL.
     * @param principal Principal từ Spring Security JWT.
     * @return {@link ReplayUrlResponse} chứa presigned URL và metadata.
     */
    @Operation(summary = "Lấy presigned URL để phát video replay",
               description = "Sinh HTTPS presigned URL từ S3. Hết hạn sau 2 giờ.")
    @GetMapping("/sessions/{sessionId}/replay-url")
    public ApiResponse<ReplayUrlResponse> getReplayPresignedUrl(
            @Parameter(description = "UUID của phiên livestream") @PathVariable UUID sessionId,
            Principal principal) {

        UUID accountId = UUID.fromString(principal.getName());
        ReplayUrlResponse response = livestreamService.getReplayPresignedUrl(sessionId, accountId);
        return ApiResponse.success("Replay URL generated", response);
    }
}

