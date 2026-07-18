package com.ventourkids.features.booking.repository;

import com.ventourkids.features.booking.entity.BookingVersionVehicle;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface BookingVersionVehicleRepository extends JpaRepository<BookingVersionVehicle, UUID> {
    List<BookingVersionVehicle> findByBookingVersion_IdOrderBySortOrderAsc(UUID bookingVersionId);
}
