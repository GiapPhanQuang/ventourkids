package com.ventourkids.features.notification.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.notification.dto.RegisterDeviceTokenRequest;
import com.ventourkids.features.notification.entity.DeviceToken;
import com.ventourkids.features.notification.repository.DeviceTokenRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Unit test cho {@link DeviceTokenService} — đăng ký/hủy FCM device token (upsert theo token).
 */
@ExtendWith(MockitoExtension.class)
class DeviceTokenServiceTest {

    @Mock
    private DeviceTokenRepository deviceTokenRepository;

    private DeviceTokenService service;
    private final UUID accountId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new DeviceTokenService(deviceTokenRepository);
    }

    @Test
    void register_blankToken_throws() {
        AppException ex = assertThrows(AppException.class,
                () -> service.register(accountId, new RegisterDeviceTokenRequest("  ", "ANDROID", null)));
        assertThat(ex.getCode()).isEqualTo("NOT_VALIDATION");
    }

    @Test
    void register_new_upsertsNormalizedPlatform() {
        when(deviceTokenRepository.findByToken("tok-1")).thenReturn(Optional.empty());
        when(deviceTokenRepository.save(any(DeviceToken.class))).thenAnswer(i -> i.getArgument(0));

        DeviceToken saved = service.register(accountId, new RegisterDeviceTokenRequest(" tok-1 ", "ios", " dev-9 "));

        assertThat(saved.getToken()).isEqualTo("tok-1");
        assertThat(saved.getPlatform()).isEqualTo("IOS");
        assertThat(saved.getAccountId()).isEqualTo(accountId);
        assertThat(saved.getDeviceId()).isEqualTo("dev-9");
    }

    @Test
    void register_defaultsPlatformToAndroid() {
        when(deviceTokenRepository.findByToken("tok-2")).thenReturn(Optional.empty());
        when(deviceTokenRepository.save(any(DeviceToken.class))).thenAnswer(i -> i.getArgument(0));

        DeviceToken saved = service.register(accountId, new RegisterDeviceTokenRequest("tok-2", null, null));

        assertThat(saved.getPlatform()).isEqualTo("ANDROID");
        assertThat(saved.getDeviceId()).isNull();
    }

    @Test
    void register_existingToken_reusesRow() {
        DeviceToken existing = new DeviceToken();
        when(deviceTokenRepository.findByToken("tok-3")).thenReturn(Optional.of(existing));
        when(deviceTokenRepository.save(any(DeviceToken.class))).thenAnswer(i -> i.getArgument(0));

        DeviceToken saved = service.register(accountId, new RegisterDeviceTokenRequest("tok-3", "ANDROID", null));

        assertThat(saved).isSameAs(existing);
        assertThat(saved.getAccountId()).isEqualTo(accountId);
    }

    @Test
    void unregister_blank_noop() {
        service.unregister(accountId, "  ");
        verify(deviceTokenRepository, never()).deleteByAccountIdAndToken(any(), any());
    }

    @Test
    void unregister_valid_deletesTrimmed() {
        service.unregister(accountId, " tok-4 ");
        verify(deviceTokenRepository).deleteByAccountIdAndToken(accountId, "tok-4");
    }

    @Test
    void findTokensForAccounts_empty_returnsEmptyWithoutQuery() {
        assertThat(service.findTokensForAccounts(Set.of())).isEmpty();
        verifyNoInteractions(deviceTokenRepository);
    }

    @Test
    void findTokensForAccounts_delegates() {
        Set<UUID> ids = Set.of(accountId);
        DeviceToken token = new DeviceToken();
        when(deviceTokenRepository.findByAccountIdIn(ids)).thenReturn(List.of(token));

        assertThat(service.findTokensForAccounts(ids)).containsExactly(token);
    }
}
