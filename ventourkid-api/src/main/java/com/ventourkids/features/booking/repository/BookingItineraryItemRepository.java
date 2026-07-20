package com.ventourkids.features.booking.repository;

import com.ventourkids.features.booking.entity.BookingItineraryItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface BookingItineraryItemRepository extends JpaRepository<BookingItineraryItem, UUID> {
    List<BookingItineraryItem> findByBookingVersion_IdOrderByStartDatetimeAsc(UUID bookingVersionId);

    /** Thứ tự hiển thị: sort_order trước, rồi giờ bắt đầu — dùng khi seed operation_checkpoints. */
    List<BookingItineraryItem> findByBookingVersion_IdOrderBySortOrderAscStartDatetimeAsc(UUID bookingVersionId);
}
