package com.ventourkids.features.notification.repository;

import com.ventourkids.features.notification.entity.NotificationCategory;
import com.ventourkids.features.notification.entity.NotificationRecipient;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface NotificationRecipientRepository extends JpaRepository<NotificationRecipient, UUID> {

    @Query("""
            SELECT nr FROM NotificationRecipient nr
            JOIN FETCH nr.notification n
            WHERE nr.accountId = :accountId
              AND (:unreadOnly = false OR nr.readAt IS NULL)
              AND (:category IS NULL OR n.category = :category)
            ORDER BY n.createdAt DESC
            """)
    Page<NotificationRecipient> findInbox(@Param("accountId") UUID accountId,
                                          @Param("unreadOnly") boolean unreadOnly,
                                          @Param("category") NotificationCategory category,
                                          Pageable pageable);

    long countByAccountIdAndReadAtIsNull(UUID accountId);

    Optional<NotificationRecipient> findByIdAndAccountId(UUID id, UUID accountId);

    @Modifying
    @Query("""
            UPDATE NotificationRecipient nr
            SET nr.readAt = :readAt
            WHERE nr.accountId = :accountId AND nr.readAt IS NULL
            """)
    int markAllRead(@Param("accountId") UUID accountId, @Param("readAt") Instant readAt);
}
