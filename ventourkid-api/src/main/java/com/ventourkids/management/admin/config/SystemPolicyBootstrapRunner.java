package com.ventourkids.management.admin.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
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
    private final ObjectMapper objectMapper;

    public SystemPolicyBootstrapRunner(SystemPolicyRepository systemPolicyRepository, ObjectMapper objectMapper) {
        this.systemPolicyRepository = systemPolicyRepository;
        this.objectMapper = objectMapper;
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
        seedRetention("FACE_ENROLLMENT", "Face enrollment biometrics",
                "Hard-delete face embeddings within 24h after tour COMPLETED.",
                1, "HARD_DELETE", 24);
        seedRetention("MEDIA", "Tour media with face recognition",
                "Hard-delete approved tour media 30 days after COMPLETED. Incident-linked media excluded.",
                30, "HARD_DELETE", null);
        seedRetention("LOCATION_TELEMETRY", "Location telemetry events",
                "Hard-delete GPS/telemetry events 30 days after tour COMPLETED.",
                30, "HARD_DELETE", null);
        seedRetention("LIVESTREAM_RECORDINGS", "Livestream recordings",
                "Hard-delete livestream S3 recordings 30 days after tour COMPLETED.",
                30, "HARD_DELETE", null);
        seedRetention("TOUR_HISTORY", "Tour operation history",
                "Archive tour history for 5 years. Audit logs remain immutable (BR-66).",
                1825, "ARCHIVE", null);
        seedRetention("INCIDENT_RECORDS", "Incident records and evidence",
                "Archive incident records for 3 years. Never purged by MEDIA retention.",
                1095, "ARCHIVE", null);
        seedDeveloperMode();
    }

    private void seedDeveloperMode() {
        if (systemPolicyRepository.findByCode("DEVELOPER_MODE").isPresent()) {
            return;
        }
        SystemPolicy policy = new SystemPolicy();
        policy.setCode("DEVELOPER_MODE");
        policy.setCategory("FEATURE");
        policy.setName("Developer mode");
        policy.setDescription(
                "When enabled, admins with DATA_RETENTION_MANAGE may manually run post-tour retention and expiry jobs.");
        policy.setValueText("false");
        ObjectNode json = objectMapper.createObjectNode();
        json.put("enabled", false);
        policy.setValueJsonb(json);
        systemPolicyRepository.save(policy);
    }

    private void seedRetention(String code, String name, String description,
                               int retentionDays, String action, Integer graceHours) {
        if (systemPolicyRepository.findByCode(code).isPresent()) {
            return;
        }
        SystemPolicy policy = new SystemPolicy();
        policy.setCode(code);
        policy.setCategory("RETENTION");
        policy.setName(name);
        policy.setDescription(description);
        policy.setValueText(String.valueOf(retentionDays));
        ObjectNode json = objectMapper.createObjectNode();
        json.put("retentionDays", retentionDays);
        json.put("expirationAction", action);
        if (graceHours != null) {
            json.put("graceHours", graceHours);
        }
        policy.setValueJsonb(json);
        systemPolicyRepository.save(policy);
    }
}
