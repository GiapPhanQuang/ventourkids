package com.ventourkids.features.authorization.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.management.admin.entity.SystemPolicy;
import com.ventourkids.management.admin.repository.SystemPolicyRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ConsentConfigurationServiceTest {
    @Mock
    private SystemPolicyRepository systemPolicyRepository;

    @InjectMocks
    private ConsentConfigurationService service;

    @Test
    void readsAndNormalizesPublicBaseUrlFromDatabase() {
        SystemPolicy policy = new SystemPolicy();
        policy.setValueText("https://app.ventourkids.vn///");
        when(systemPolicyRepository.findByCode(ConsentConfigurationService.PUBLIC_BASE_URL_POLICY))
                .thenReturn(Optional.of(policy));

        assertThat(service.publicBaseUrl()).isEqualTo("https://app.ventourkids.vn");
    }

    @Test
    void rejectsMissingDatabasePolicyInsteadOfFallingBackToEnvironment() {
        when(systemPolicyRepository.findByCode(ConsentConfigurationService.PUBLIC_BASE_URL_POLICY))
                .thenReturn(Optional.empty());

        assertThatThrownBy(service::publicBaseUrl).isInstanceOf(AppException.class);
    }

    @Test
    void rejectsUrlWithPathQueryOrFragment() {
        assertThatThrownBy(() -> ConsentConfigurationService.normalizeAndValidate(
                "https://app.ventourkids.vn/path?source=test"))
                .isInstanceOf(AppException.class);
    }
}
