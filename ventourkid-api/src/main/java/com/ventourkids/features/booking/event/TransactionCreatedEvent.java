package com.ventourkids.features.booking.event;

import com.ventourkids.features.booking.entity.TransactionType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record TransactionCreatedEvent(
        UUID transactionId,
        UUID contractId,
        BigDecimal amount,
        TransactionType type,
        Instant occurredAt) {
}
