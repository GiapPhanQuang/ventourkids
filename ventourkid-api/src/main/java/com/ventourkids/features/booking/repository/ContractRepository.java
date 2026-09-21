package com.ventourkids.features.booking.repository;

import com.ventourkids.features.booking.entity.Contract;
import com.ventourkids.features.booking.entity.ContractStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ContractRepository extends JpaRepository<Contract, UUID> {
    List<Contract> findByBookingVersion_Id(UUID bookingVersionId);

    boolean existsByBookingVersion_IdAndStatusIn(UUID bookingVersionId, List<ContractStatus> statuses);

    List<Contract> findByStatus(ContractStatus status);

    List<Contract> findByRevenueRecognizedAtIsNotNullOrderByRevenueRecognizedAtDesc();

    boolean existsByBookingVersion_Booking_IdAndStatusIn(UUID bookingId, List<ContractStatus> statuses);

    boolean existsByBookingVersion_Booking_IdAndRevenueRecognizedAtNotNull(UUID bookingId);
}
