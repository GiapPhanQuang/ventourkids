package com.ventourkids.features.booking.event;

import com.ventourkids.features.booking.entity.Transaction;
import jakarta.persistence.PostPersist;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
public class TransactionNotificationEntityListener {

    private static ApplicationEventPublisher publisher;

    public TransactionNotificationEntityListener(ApplicationEventPublisher publisher) {
        TransactionNotificationEntityListener.publisher = publisher;
    }

    @PostPersist
    public void afterPersist(Transaction transaction) {
        if (publisher == null || transaction == null) {
            return;
        }
        publisher.publishEvent(new TransactionCreatedEvent(
                transaction.getId(),
                transaction.getContract() != null ? transaction.getContract().getId() : null,
                transaction.getAmount(),
                transaction.getType(),
                Instant.now()));
    }
}
