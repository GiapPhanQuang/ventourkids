package com.ventourkids.features.notification.repository;

import com.ventourkids.features.notification.entity.DeviceToken;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DeviceTokenRepository extends JpaRepository<DeviceToken, UUID> {
    Optional<DeviceToken> findByToken(String token);

    List<DeviceToken> findByAccountIdIn(Collection<UUID> accountIds);

    void deleteByAccountIdAndToken(UUID accountId, String token);
}
