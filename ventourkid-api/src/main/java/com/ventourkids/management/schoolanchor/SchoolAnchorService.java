package com.ventourkids.management.schoolanchor;

import com.ventourkids.management.activity.entity.Activity;
import com.ventourkids.management.activity.entity.ActivityKind;
import com.ventourkids.management.activity.entity.ActivityStatus;
import com.ventourkids.management.activity.repository.ActivityRepository;
import com.ventourkids.management.destination.entity.Destination;
import com.ventourkids.management.destination.entity.DestinationStatus;
import com.ventourkids.management.destination.repository.DestinationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

/**
 * "Điểm-neo" đón/trả học sinh của một trường
 * (ADR-BOOKING-student-pickup-dropoff-and-school-anchor).
 *
 * <p>Mỗi trường có đúng một <b>destination-neo</b> ({@code school_id} trỏ về trường, giữ toạ độ) +
 * hai <b>activity hệ thống</b> đón/trả ({@link ActivityKind#PICKUP}/{@link ActivityKind#DROPOFF})
 * gắn với nó. Đây là nguồn toạ độ + mốc điểm danh DUY NHẤT cho đón/trả — tracking và điểm danh
 * đọc một chỗ (destinations/activity_templates), không tách School.</p>
 *
 * <p>Nhận tham số thô (schoolId/name/address) để không phụ thuộc module Identity — có thể gọi từ
 * mọi đường tạo trường (managed, đăng ký) và từ Booking khi tạo đề xuất, cùng backfill lúc khởi động.
 * Toàn bộ thao tác <b>idempotent</b>: gọi lại nhiều lần không tạo trùng.</p>
 */
@Service
public class SchoolAnchorService {

    private final DestinationRepository destinationRepository;
    private final ActivityRepository activityRepository;

    public SchoolAnchorService(DestinationRepository destinationRepository, ActivityRepository activityRepository) {
        this.destinationRepository = destinationRepository;
        this.activityRepository = activityRepository;
    }

    /** Tham chiếu neo: destination + 2 activity đón/trả (id + tên) để Booking chèn/hiển thị. */
    public record AnchorRef(UUID destinationId, UUID pickupActivityId, String pickupActivityName,
            UUID dropoffActivityId, String dropoffActivityName) {
    }

    /**
     * Đảm bảo trường có destination-neo + 2 activity đón/trả; tạo phần còn thiếu. Idempotent.
     * {@code schoolName} dùng làm tên destination-neo (để tên nhận diện booking không lặp — dedupe
     * ở BookingService loại destination trùng tên trường).
     */
    @Transactional
    public AnchorRef ensureAnchor(UUID schoolId, String schoolName, String address) {
        String safeName = schoolName != null && !schoolName.isBlank() ? schoolName.trim() : "Trường";
        Destination anchor = destinationRepository.findFirstBySchoolId(schoolId).orElseGet(() -> {
            Destination d = new Destination();
            d.setSchoolId(schoolId);
            d.setName(safeName);
            d.setAddress(address);
            d.setStatus(DestinationStatus.ACTIVE);
            return destinationRepository.save(d);
        });

        Activity pickup = ensureActivity(anchor, ActivityKind.PICKUP, "Đón học sinh tại " + safeName);
        Activity dropoff = ensureActivity(anchor, ActivityKind.DROPOFF, "Trả học sinh tại " + safeName);

        return new AnchorRef(anchor.getId(), pickup.getId(), pickup.getName(),
                dropoff.getId(), dropoff.getName());
    }

    /** Đọc neo nếu đã tồn tại (không tạo) — dùng cho toResponse/read. */
    @Transactional(readOnly = true)
    public Optional<AnchorRef> findAnchor(UUID schoolId) {
        return destinationRepository.findFirstBySchoolId(schoolId).flatMap(anchor -> {
            Optional<Activity> pickup = activityRepository.findFirstByDestination_IdAndKind(anchor.getId(), ActivityKind.PICKUP);
            Optional<Activity> dropoff = activityRepository.findFirstByDestination_IdAndKind(anchor.getId(), ActivityKind.DROPOFF);
            if (pickup.isEmpty() || dropoff.isEmpty()) {
                return Optional.empty();
            }
            return Optional.of(new AnchorRef(anchor.getId(),
                    pickup.get().getId(), pickup.get().getName(),
                    dropoff.get().getId(), dropoff.get().getName()));
        });
    }

    private Activity ensureActivity(Destination anchor, ActivityKind kind, String name) {
        return activityRepository.findFirstByDestination_IdAndKind(anchor.getId(), kind).orElseGet(() -> {
            Activity a = new Activity();
            a.setName(name);
            a.setDestination(anchor);
            a.setKind(kind);
            a.setStatus(ActivityStatus.ACTIVE);
            return activityRepository.save(a);
        });
    }
}
