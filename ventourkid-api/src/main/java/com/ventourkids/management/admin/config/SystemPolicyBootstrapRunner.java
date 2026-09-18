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
        seedRetention("TOUR_HISTORY", "Tour operation history",
                "Archive tour history for 5 years. Audit logs remain immutable (BR-66).",
                1825, "ARCHIVE", null);
        seedRetention("INCIDENT_RECORDS", "Incident records and evidence",
                "Archive incident records for 3 years. Never purged by MEDIA retention.",
                1095, "ARCHIVE", null);
        seedDeveloperMode();
        seedTourCancellationPolicy();
    }

    private void seedTourCancellationPolicy() {
        if (systemPolicyRepository.findByCode("TOUR_CANCELLATION").isPresent()) {
            return;
        }
        SystemPolicy policy = new SystemPolicy();
        policy.setCode("TOUR_CANCELLATION");
        policy.setCategory("BOOKING");
        policy.setName("Tour cancellation refund bands");
        policy.setDescription(
                "Suggested refund when cancelling ACCEPTED/CONFIRMED tours (school / operator fault / force majeure).");
        policy.setValueText("gte14");
        ObjectNode root = objectMapper.createObjectNode();
        ObjectNode bands = root.putObject("bands");
        bands.putObject("gte14").put("minDays", 14).put("keepDepositPercent", 0)
                .put("description", "Hoàn 100% đã thu trừ phí cố định");
        bands.putObject("d7_13").put("minDays", 7).put("maxDays", 13).put("keepDepositPercent", 50)
                .put("description", "Giữ 50% cọc");
        bands.putObject("d3_6").put("minDays", 3).put("maxDays", 6).put("keepDepositPercent", 100)
                .put("description", "Giữ 100% cọc");
        bands.putObject("lt3").put("maxDays", 2).put("keepDepositPercent", 100).put("noRefund", true)
                .put("description", "Không hoàn");
        root.put("operatorFaultFullRefund", true);
        root.put("forceMajeureFullRefund", true);
        policy.setValueJsonb(root);
        systemPolicyRepository.save(policy);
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
