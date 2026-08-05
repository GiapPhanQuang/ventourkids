package com.ventourkids.features.notification.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * Unit test cho {@link FcmPushService} — nhánh không gửi (disabled / chưa ready / rỗng).
 * (Đường gửi FCM thật gọi Firebase static → thuộc integration, không unit ở đây.)
 */
@ExtendWith(MockitoExtension.class)
class FcmPushServiceTest {

    @Mock
    private DeviceTokenService deviceTokenService;

    @Test
    void disabled_isNotReady_andPushIsNoop() {
        FcmPushService service = new FcmPushService(deviceTokenService, false, "");

        assertThat(service.isReady()).isFalse();
        service.pushToAccounts(Set.of(UUID.randomUUID()), null);

        verifyNoInteractions(deviceTokenService);
    }

    @Test
    void enabledButNotInitialized_isNotReady() {
        FcmPushService service = new FcmPushService(deviceTokenService, true, "/no/such/creds.json");
        // init() @PostConstruct không chạy trong unit test → ready=false
        assertThat(service.isReady()).isFalse();
    }

    @Test
    void readyButEmptyAccounts_isNoop() {
        FcmPushService service = new FcmPushService(deviceTokenService, true, "");
        ReflectionTestUtils.setField(service, "ready", true);
        assertThat(service.isReady()).isTrue();

        service.pushToAccounts(Set.of(), null);

        verifyNoInteractions(deviceTokenService);
    }
}
