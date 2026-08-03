package com.ventourkids.management.admin.config;

import com.ventourkids.features.appdistribution.service.AppDistributionPolicyService;
import com.ventourkids.features.authorization.service.ConsentConfigurationService;
import com.ventourkids.management.admin.entity.SystemPolicy;
import com.ventourkids.management.admin.repository.SystemPolicyRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class SystemPolicyBootstrapRunner implements ApplicationRunner {
    private final SystemPolicyRepository systemPolicyRepository;

    public SystemPolicyBootstrapRunner(SystemPolicyRepository systemPolicyRepository) {
        this.systemPolicyRepository = systemPolicyRepository;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (systemPolicyRepository.findByCode(AppDistributionPolicyService.APK_DOWNLOAD_URL_POLICY).isEmpty()) {
            SystemPolicy policy = new SystemPolicy();
            policy.setCode(AppDistributionPolicyService.APK_DOWNLOAD_URL_POLICY);
            policy.setCategory("MOBILE");
            policy.setName("Android APK download URL");
            policy.setDescription("Public HTTPS URL used by invitation pages to download the VentourKids Android APK.");
            policy.setValueText("");
            systemPolicyRepository.save(policy);
        }
        if (systemPolicyRepository.findByCode(ConsentConfigurationService.PUBLIC_BASE_URL_POLICY).isEmpty()) {
            SystemPolicy policy = new SystemPolicy();
            policy.setCode(ConsentConfigurationService.PUBLIC_BASE_URL_POLICY);
            policy.setCategory("CONSENT");
            policy.setName("Consent public web origin");
            policy.setDescription("Public web origin used in consent links sent to parents.");
            policy.setValueText(ConsentConfigurationService.DEFAULT_PUBLIC_BASE_URL);
            systemPolicyRepository.save(policy);
        }
    }
}
