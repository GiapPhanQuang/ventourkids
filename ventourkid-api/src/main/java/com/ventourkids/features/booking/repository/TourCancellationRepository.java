package com.ventourkids.features.booking.repository;

import com.ventourkids.features.booking.entity.TourCancellation;
import com.ventourkids.features.booking.entity.TourCancellationStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TourCancellationRepository extends JpaRepository<TourCancellation, UUID> {

    Optional<TourCancellation> findByBookingIdAndStatus(UUID bookingId, TourCancellationStatus status);

    List<TourCancellation> findByBookingIdOrderByCreatedAtDesc(UUID bookingId);

    List<TourCancellation> findByStatusOrderByCreatedAtDesc(TourCancellationStatus status);

    boolean existsByBookingIdAndStatus(UUID bookingId, TourCancellationStatus status);
}
