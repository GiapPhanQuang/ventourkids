package com.ventourkids.features.notification.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.notification.dto.RegisterDeviceTokenRequest;
import com.ventourkids.features.notification.entity.DeviceToken;
import com.ventourkids.features.notification.repository.DeviceTokenRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class DeviceTokenService {

    private final DeviceTokenRepository deviceTokenRepository;

    public DeviceTokenService(DeviceTokenRepository deviceTokenRepository) {
        this.deviceTokenRepository = deviceTokenRepository;
    }

    @Transactional
    public DeviceToken register(UUID accountId, RegisterDeviceTokenRequest request) {
        if (accountId == null || request == null || !StringUtils.hasText(request.token())) {
            throw new AppException("NOT_VALIDATION", "FCM token is required", HttpStatus.BAD_REQUEST);
        }
        String token = request.token().trim();
        String platform = StringUtils.hasText(request.platform())
                ? request.platform().trim().toUpperCase(Locale.ROOT)
                : "ANDROID";
        String deviceId = StringUtils.hasText(request.deviceId()) ? request.deviceId().trim() : null;

        DeviceToken row = deviceTokenRepository.findByToken(token).orElseGet(DeviceToken::new);
        row.setAccountId(accountId);
        row.setToken(token);
        row.setPlatform(platform);
        row.setDeviceId(deviceId);
        return deviceTokenRepository.save(row);
    }

    @Transactional
    public void unregister(UUID accountId, String token) {
        if (accountId == null || !StringUtils.hasText(token)) {
            return;
        }
        deviceTokenRepository.deleteByAccountIdAndToken(accountId, token.trim());
    }

    @Transactional(readOnly = true)
    public List<DeviceToken> findTokensForAccounts(Set<UUID> accountIds) {
        if (accountIds == null || accountIds.isEmpty()) {
            return List.of();
        }
        return deviceTokenRepository.findByAccountIdIn(accountIds);
    }
}
