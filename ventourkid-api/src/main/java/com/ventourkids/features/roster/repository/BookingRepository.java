package com.ventourkids.features.roster.repository;

import com.ventourkids.features.booking.entity.Booking;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

/**
 * Persists booking references used by roster imports.
 */
public interface BookingRepository extends JpaRepository<Booking, UUID> {
}
