package com.ventourkids.features.livestream.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Thực thể JPA đại diện cho một phiên Livestream.
 *
 * <p>Mỗi phiên được gắn với một Tour và do một Tour Guide khởi tạo.
 * Trạng thái của phiên được quản lý qua {@link LivestreamStatus}.
 * Sau khi kết thúc, {@code s3Url} chứa đường dẫn file MP4 trên Amazon S3.</p>
 *
 * <p>Tham chiếu thiết kế: {@code KTBMS-MEDIA-IMP-001} §5.2</p>
 */
@Entity
@Table(name = "livestream_sessions")
public class LivestreamSession {

    /** Khóa chính dạng UUID, tự sinh trên DB. */
    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private UUID id;

    /**
     * ID của Tour mà phiên này thuộc về.
     * FK tới bảng {@code tours} — sẽ ánh xạ entity sau khi module Tour được triển khai.
     */
    @Column(name = "tour_id", nullable = false)
    private UUID tourId;

    @Column(name = "operation_vehicle_id")
    private UUID operationVehicleId;

    @Column(name = "checkpoint_id")
    private UUID checkpointId;

    @Column(name = "operation_plan_item_id")
    private UUID operationPlanItemId;

    @Enumerated(EnumType.STRING)
    @Column(name = "audience_scope", nullable = false, length = 32)
    private LivestreamAudienceScope audienceScope = LivestreamAudienceScope.VEHICLE;

    /**
     * ID của Tour Guide đã khởi tạo phiên.
     * Tham chiếu tới {@link com.ventourkids.features.identity.entity.Account#getId()}.
     */
    @Column(name = "guide_id", nullable = false)
    private UUID guideId;

    /**
     * Room name trên LiveKit Server.
     * Được đặt theo {@code tourId} để đảm bảo unique theo Tour.
     */
    @Column(name = "livekit_room_id", nullable = false, unique = true)
    private String livekitRoomId;

    @Column(name = "title")
    private String title;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    /**
     * ID của LiveKit Egress Job — dùng để dừng hoặc theo dõi trạng thái recording.
     * Null nếu Egress chưa được khởi động.
     */
    @Column(name = "egress_id")
    private String egressId;

    @Column(name = "thumbnail_url", columnDefinition = "TEXT")
    private String thumbnailUrl;

    /**
     * Trạng thái hiện tại của phiên livestream.
     * Xem {@link LivestreamStatus} để biết các trạng thái hợp lệ.
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private LivestreamStatus status = LivestreamStatus.PENDING;

    /**
     * Đường dẫn tới file MP4 trên Amazon S3 sau khi recording hoàn tất.
     * Được cập nhật bởi LiveKit Webhook khi Egress hoàn thành.
     */
    @Column(name = "s3_url")
    private String s3Url;

    @Column(name = "recording_ready_at")
    private Instant recordingReadyAt;

    @Column(name = "recording_retention_expires_at")
    private Instant recordingRetentionExpiresAt;

    @Column(name = "recording_retention_days")
    private Integer recordingRetentionDays;

    @Column(name = "recording_retention_policy", length = 64)
    private String recordingRetentionPolicy;

    /**
     * Số lượng viewer đang xem hiện tại (được cache và cập nhật realtime).
     * Không phải giá trị lịch sử chính xác — chỉ dùng cho hiển thị UI.
     */
    @Column(name = "viewer_count", nullable = false)
    private int viewerCount = 0;

    /** Thời điểm Guide bắt đầu publish media. */
    @Column(name = "started_at")
    private Instant startedAt;

    /** Thời điểm phiên livestream kết thúc. */
    @Column(name = "ended_at")
    private Instant endedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /**
     * Danh sách tương tác (chat, reaction) trong phiên này — stored as JSONB.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "interactions", nullable = false, columnDefinition = "jsonb")
    private List<java.util.Map<String, Object>> interactions = new ArrayList<>();

    @PrePersist
    void prePersist() {
        Instant now = Instant.now();
        if (id == null) id = UUID.randomUUID();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = Instant.now();
    }

    // ── Getters & Setters ──────────────────────────────────────────────────────

    /** @return khóa chính UUID của phiên. */
    public UUID getId() { return id; }

    /** @return UUID của tour tương ứng. */
    public UUID getTourId() { return tourId; }

    /** @param tourId UUID của tour cần gán. */
    public void setTourId(UUID tourId) { this.tourId = tourId; }

    public UUID getOperationVehicleId() {
        return operationVehicleId;
    }

    public void setOperationVehicleId(UUID operationVehicleId) {
        this.operationVehicleId = operationVehicleId;
    }

    public UUID getCheckpointId() {
        return checkpointId;
    }

    public void setCheckpointId(UUID checkpointId) {
        this.checkpointId = checkpointId;
    }

    public UUID getOperationPlanItemId() {
        return operationPlanItemId;
    }

    public void setOperationPlanItemId(UUID operationPlanItemId) {
        this.operationPlanItemId = operationPlanItemId;
    }

    public LivestreamAudienceScope getAudienceScope() {
        return audienceScope;
    }

    public void setAudienceScope(LivestreamAudienceScope audienceScope) {
        this.audienceScope = audienceScope != null ? audienceScope : LivestreamAudienceScope.VEHICLE;
    }

    /** @return UUID của Guide đã tạo phiên. */
    public UUID getGuideId() { return guideId; }

    /** @param guideId UUID của Guide cần gán. */
    public void setGuideId(UUID guideId) { this.guideId = guideId; }

    /** @return Room name trên LiveKit. */
    public String getLivekitRoomId() {
        return livekitRoomId;
    }

    public void setLivekitRoomId(String livekitRoomId) {
        this.livekitRoomId = livekitRoomId;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    /** @return LiveKit Egress Job ID hoặc null. */
    public String getEgressId() { return egressId; }

    /** @param egressId LiveKit Egress Job ID. */
    public void setEgressId(String egressId) { this.egressId = egressId; }

    public String getThumbnailUrl() { return thumbnailUrl; }
    public void setThumbnailUrl(String thumbnailUrl) { this.thumbnailUrl = thumbnailUrl; }

    /** @return Trạng thái hiện tại của phiên. */
    public LivestreamStatus getStatus() { return status; }

    /** @param status Trạng thái mới cần cập nhật. */
    public void setStatus(LivestreamStatus status) { this.status = status; }

    /** @return URL S3 của file ghi hình hoặc null. */
    public String getS3Url() { return s3Url; }

    /** @param s3Url URL S3 cần lưu. */
    public void setS3Url(String s3Url) { this.s3Url = s3Url; }

    public Instant getRecordingReadyAt() { return recordingReadyAt; }

    public void setRecordingReadyAt(Instant recordingReadyAt) { this.recordingReadyAt = recordingReadyAt; }

    public Instant getRecordingRetentionExpiresAt() { return recordingRetentionExpiresAt; }

    public void setRecordingRetentionExpiresAt(Instant recordingRetentionExpiresAt) {
        this.recordingRetentionExpiresAt = recordingRetentionExpiresAt;
    }

    public Integer getRecordingRetentionDays() { return recordingRetentionDays; }

    public void setRecordingRetentionDays(Integer recordingRetentionDays) {
        this.recordingRetentionDays = recordingRetentionDays;
    }

    public String getRecordingRetentionPolicy() { return recordingRetentionPolicy; }

    public void setRecordingRetentionPolicy(String recordingRetentionPolicy) {
        this.recordingRetentionPolicy = recordingRetentionPolicy;
    }

    /** @return Số viewer đang xem. */
    public int getViewerCount() { return viewerCount; }

    /** @param viewerCount Số viewer cần cập nhật. */
    public void setViewerCount(int viewerCount) { this.viewerCount = viewerCount; }

    /** @return Thời điểm bắt đầu phát sóng. */
    public Instant getStartedAt() { return startedAt; }

    /** @param startedAt Thời điểm bắt đầu. */
    public void setStartedAt(Instant startedAt) { this.startedAt = startedAt; }

    /** @return Thời điểm kết thúc phát sóng. */
    public Instant getEndedAt() { return endedAt; }

    /** @param endedAt Thời điểm kết thúc. */
    public void setEndedAt(Instant endedAt) { this.endedAt = endedAt; }

    /** @return Thời điểm tạo bản ghi. */
    public Instant getCreatedAt() { return createdAt; }

    /** @return Thời điểm cập nhật lần cuối. */
    public Instant getUpdatedAt() { return updatedAt; }

    /** @return Danh sách tương tác trong phiên. */
    public List<java.util.Map<String, Object>> getInteractions() { return interactions; }

    public void setInteractions(List<java.util.Map<String, Object>> interactions) {
        this.interactions = interactions != null ? interactions : new ArrayList<>();
    }
}
