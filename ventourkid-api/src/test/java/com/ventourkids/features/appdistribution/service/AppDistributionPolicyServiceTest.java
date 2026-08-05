package com.ventourkids.features.appdistribution.service;

import com.ventourkids.management.admin.entity.SystemPolicy;
import com.ventourkids.management.admin.repository.SystemPolicyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * Unit test cho {@link AppDistributionPolicyService} — đọc URL tải APK từ SystemPolicy.
 */
@ExtendWith(MockitoExtension.class)
class AppDistributionPolicyServiceTest {

    @Mock
    private SystemPolicyRepository systemPolicyRepository;

    private AppDistributionPolicyService service;

    @BeforeEach
    void setUp() {
        service = new AppDistributionPolicyService(systemPolicyRepository);
    }

    @Test
    void publicConfiguration_returnsTrimmedUrl_whenPolicyPresent() {
        SystemPolicy policy = new SystemPolicy();
        policy.setValueText("  https://cdn.ventourkids/app.apk  ");
        when(systemPolicyRepository.findByCode(AppDistributionPolicyService.APK_DOWNLOAD_URL_POLICY))
                .thenReturn(Optional.of(policy));

        assertThat(service.publicConfiguration().apkDownloadUrl())
                .isEqualTo("https://cdn.ventourkids/app.apk");
    }

    @Test
    void publicConfiguration_returnsNull_whenValueBlank() {
        SystemPolicy policy = new SystemPolicy();
        policy.setValueText("   ");
        when(systemPolicyRepository.findByCode(AppDistributionPolicyService.APK_DOWNLOAD_URL_POLICY))
                .thenReturn(Optional.of(policy));

        assertThat(service.publicConfiguration().apkDownloadUrl()).isNull();
    }

    @Test
    void publicConfiguration_returnsNull_whenPolicyAbsent() {
        when(systemPolicyRepository.findByCode(AppDistributionPolicyService.APK_DOWNLOAD_URL_POLICY))
                .thenReturn(Optional.empty());

        assertThat(service.publicConfiguration().apkDownloadUrl()).isNull();
    }
}
