package com.ventourkids.features.booking.repository;

import com.ventourkids.features.booking.entity.BookingTransferHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface BookingTransferHistoryRepository extends JpaRepository<BookingTransferHistory, UUID> {
    /** Lấy toàn bộ lịch sử chuyển giao của một Booking theo thứ tự thời gian (mới nhất cuối). */
    List<BookingTransferHistory> findByBookingIdOrderByCreatedAtAsc(UUID bookingId);

    /** Manager workload audit feed, newest transfer first. */
    List<BookingTransferHistory> findAllByOrderByCreatedAtDesc();
}
