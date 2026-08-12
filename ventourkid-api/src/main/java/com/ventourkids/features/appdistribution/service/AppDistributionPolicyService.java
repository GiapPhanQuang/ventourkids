package com.ventourkids.features.appdistribution.service;

import com.ventourkids.features.appdistribution.dto.AppDistributionResponse;
import com.ventourkids.management.admin.entity.SystemPolicy;
import com.ventourkids.management.admin.repository.SystemPolicyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AppDistributionPolicyService {
    public static final String APK_DOWNLOAD_URL_POLICY = "MOBILE_APK_DOWNLOAD_URL";
    private final SystemPolicyRepository systemPolicyRepository;

    @Transactional(readOnly = true)
    public AppDistributionResponse publicConfiguration() {
        String url = systemPolicyRepository.findByCode(APK_DOWNLOAD_URL_POLICY)
                .map(SystemPolicy::getValueText).map(String::trim).filter(value -> !value.isBlank()).orElse(null);
        return new AppDistributionResponse(url);
    }
}
