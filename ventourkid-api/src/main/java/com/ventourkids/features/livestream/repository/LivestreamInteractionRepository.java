package com.ventourkids.features.livestream.repository;

import com.ventourkids.features.livestream.entity.LivestreamInteraction;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

/**
 * Repository truy cập dữ liệu cho {@link LivestreamInteraction}.
 *
 * <p>Hỗ trợ lấy lịch sử tương tác theo phiên với phân trang.
 * Thứ tự mặc định theo {@code created_at DESC} được xác định bởi Pageable.</p>
 *
 * <p>Tham chiếu: {@code KTBMS-MEDIA-IMP-001} §8.2</p>
 */
@Repository
public interface LivestreamInteractionRepository extends JpaRepository<LivestreamInteraction, UUID> {

    /**
     * Lấy danh sách tương tác trong một phiên livestream, hỗ trợ phân trang.
     *
     * <p>Sử dụng để hiển thị lịch sử chat cho Viewer khi vào phòng muộn
     * hoặc để load thêm tin nhắn.</p>
     *
     * @param sessionId UUID của {@link com.ventourkids.features.livestream.entity.LivestreamSession}.
     * @param pageable  Thông tin phân trang và sắp xếp.
     * @return Trang kết quả chứa các tương tác.
     */
    Page<LivestreamInteraction> findBySessionId(UUID sessionId, Pageable pageable);
}
