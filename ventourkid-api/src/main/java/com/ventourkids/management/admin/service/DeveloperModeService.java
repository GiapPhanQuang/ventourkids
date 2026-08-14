package com.ventourkids.management.admin.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.service.AuditEventService;
import com.ventourkids.management.admin.dto.DeveloperModeResponse;
import com.ventourkids.management.admin.entity.SystemPolicy;
import com.ventourkids.management.admin.repository.SystemPolicyRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

@Service
public class DeveloperModeService {

    public static final String POLICY_CODE = "DEVELOPER_MODE";

    private final SystemPolicyRepository systemPolicyRepository;
    private final ObjectMapper objectMapper;
    private final AuditEventService auditEventService;

    public DeveloperModeService(
            SystemPolicyRepository systemPolicyRepository,
            ObjectMapper objectMapper,
            AuditEventService auditEventService) {
        this.systemPolicyRepository = systemPolicyRepository;
        this.objectMapper = objectMapper;
        this.auditEventService = auditEventService;
    }

    @Transactional(readOnly = true)
    public boolean isEnabled() {
        return systemPolicyRepository.findByCode(POLICY_CODE)
                .map(this::readEnabled)
                .orElse(false);
    }

    @Transactional(readOnly = true)
    public DeveloperModeResponse getMode() {
        return new DeveloperModeResponse(isEnabled());
    }

    @Transactional
    public DeveloperModeResponse setEnabled(UUID actorId, boolean enabled) {
        SystemPolicy policy = systemPolicyRepository.findByCode(POLICY_CODE)
                .orElseGet(this::createDefaultPolicy);
        boolean previous = readEnabled(policy);
        ObjectNode json = objectMapper.createObjectNode();
        json.put("enabled", enabled);
        policy.setValueJsonb(json);
        policy.setValueText(Boolean.toString(enabled));
        policy.setUpdatedBy(actorId);
        systemPolicyRepository.save(policy);

        auditEventService.write(
                "SYSTEM",
                "DEVELOPER_MODE_CHANGED",
                actorId,
                policy.getId(),
                "SYSTEM_POLICY",
                "Developer mode " + (enabled ? "enabled" : "disabled"),
                Map.of("enabled", enabled, "previous", previous));

        return new DeveloperModeResponse(enabled);
    }

    public void requireEnabled() {
        if (!isEnabled()) {
            throw new AppException(
                    "DEV_MODE_DISABLED",
                    "Chế độ nhà phát triển đang tắt. Hãy bật tại trang Công cụ nhà phát triển trước.",
                    HttpStatus.FORBIDDEN);
        }
    }

    private SystemPolicy createDefaultPolicy() {
        SystemPolicy policy = new SystemPolicy();
        policy.setCode(POLICY_CODE);
        policy.setCategory("FEATURE");
        policy.setName("Developer mode");
        policy.setDescription(
                "When enabled, admins with DATA_RETENTION_MANAGE may manually run post-tour retention and expiry jobs.");
        policy.setValueText("false");
        ObjectNode json = objectMapper.createObjectNode();
        json.put("enabled", false);
        policy.setValueJsonb(json);
        return systemPolicyRepository.save(policy);
    }

    private boolean readEnabled(SystemPolicy policy) {
        if (policy.getValueJsonb() != null && policy.getValueJsonb().has("enabled")) {
            return policy.getValueJsonb().get("enabled").asBoolean(false);
        }
        return Boolean.parseBoolean(policy.getValueText());
    }
}
