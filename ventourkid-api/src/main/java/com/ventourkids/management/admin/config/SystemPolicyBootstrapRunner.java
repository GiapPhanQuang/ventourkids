package com.ventourkids.management.admin.config;

import com.ventourkids.features.appdistribution.service.AppDistributionPolicyService;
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
        if (systemPolicyRepository.findByCode(AppDistributionPolicyService.APK_DOWNLOAD_URL_POLICY).isPresent()) return;
        SystemPolicy policy = new SystemPolicy();
        policy.setCode(AppDistributionPolicyService.APK_DOWNLOAD_URL_POLICY);
        policy.setCategory("MOBILE");
        policy.setName("Android APK download URL");
        policy.setDescription("Public HTTPS URL used by invitation pages to download the VentourKids Android APK.");
        policy.setValueText("");
        systemPolicyRepository.save(policy);
    }
}
