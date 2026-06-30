package com.ventourkids.features.livestream.repository;

import com.ventourkids.features.livestream.entity.LivestreamSession;
import com.ventourkids.features.livestream.entity.LivestreamStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Repository truy cập dữ liệu cho {@link LivestreamSession}.
 *
 * <p>Kế thừa Spring Data JPA — tất cả CRUD operations được tự sinh.
 * Chỉ khai báo các query bổ sung cần thiết cho business logic.</p>
 *
 * <p>Tham chiếu: {@code KTBMS-MEDIA-IMP-001} §8.2</p>
 */
@Repository
public interface LivestreamSessionRepository extends JpaRepository<LivestreamSession, UUID> {

    /**
     * Lấy tất cả các phiên theo trạng thái.
     */
    List<LivestreamSession> findAllByStatus(LivestreamStatus status);

    /**
     * Tìm phiên livestream đang hoạt động theo ID tour.
     *
     * <p>Sử dụng để kiểm tra phòng đã tồn tại trước khi tạo mới,
     * và để lấy token viewer khi có luồng đang phát.</p>
     *
     * @param tourId ID của tour cần tìm.
     * @param status Trạng thái cần lọc (thường là {@link LivestreamStatus#LIVE}).
     * @return Optional chứa phiên nếu tồn tại.
     */
    Optional<LivestreamSession> findFirstByTourIdAndStatusOrderByStartedAtDesc(UUID tourId, LivestreamStatus status);

    /**
     * Tìm phiên livestream đang hoạt động gần nhất theo ID tour và ID guide.
     */
    Optional<LivestreamSession> findFirstByTourIdAndGuideIdAndStatusOrderByStartedAtDesc(UUID tourId, UUID guideId, LivestreamStatus status);

    /**
     * Tìm phiên livestream theo LiveKit Room ID.
     *
     * <p>Được gọi khi xử lý Webhook từ LiveKit để ánh xạ event về đúng session.</p>
     *
     * @param livekitRoomId Room name trên LiveKit Server.
     * @return Optional chứa phiên nếu tìm thấy.
     */
    Optional<LivestreamSession> findByLivekitRoomId(String livekitRoomId);

    /**
     * Tìm phiên livestream theo Egress Job ID.
     *
     * <p>Được dùng khi nhận sự kiện {@code egress_ended} từ LiveKit Webhook
     * để cập nhật {@code s3Url}.</p>
     *
     * @param egressId ID của Egress Job trên LiveKit.
     * @return Optional chứa phiên nếu tìm thấy.
     */
    Optional<LivestreamSession> findByEgressId(String egressId);

    /**
     * Kiểm tra phòng livestream đang tồn tại theo tourId.
     *
     * @param tourId ID tour cần kiểm tra.
     * @param status Trạng thái (thường LIVE).
     * @return true nếu đã có phiên với status tương ứng.
     */
    boolean existsByTourIdAndGuideIdAndStatus(UUID tourId, UUID guideId, LivestreamStatus status);
}
