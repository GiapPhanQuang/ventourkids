package com.ventourkids.features.notification.repository;

import com.ventourkids.features.notification.entity.Notification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    @Query("SELECT COUNT(n) > 0 FROM Notification n WHERE n.sourceEvent = :sourceEvent")
    boolean existsBySourceEvent(@Param("sourceEvent") String sourceEvent);
}
