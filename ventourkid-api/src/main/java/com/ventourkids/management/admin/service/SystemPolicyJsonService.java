package com.ventourkids.management.admin.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.management.admin.entity.SystemPolicy;
import com.ventourkids.management.admin.repository.SystemPolicyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

@Service
@RequiredArgsConstructor
public class SystemPolicyJsonService {

    private final SystemPolicyRepository systemPolicyRepository;
    private final ObjectMapper objectMapper;

    @Transactional(readOnly = true)
    public Optional<SystemPolicy> findByCode(String code) {
        return systemPolicyRepository.findByCode(code);
    }

    @Transactional(readOnly = true)
    public Optional<SystemPolicy> findByCategoryAndCode(String category, String code) {
        return systemPolicyRepository.findByCategoryAndCode(category, code);
    }

    @Transactional(readOnly = true)
    public <T> Optional<T> readAs(String code, Class<T> type) {
        return systemPolicyRepository.findByCode(code)
                .map(SystemPolicy::getValueJsonb)
                .filter(node -> node != null && !node.isNull())
                .map(node -> objectMapper.convertValue(node, type));
    }

    @Transactional
    public SystemPolicy writeJson(
            String category,
            String code,
            String name,
            String valueText,
            JsonNode valueJsonb,
            UUID actorId) {
        SystemPolicy policy = systemPolicyRepository.findByCode(code)
                .orElseGet(() -> {
                    SystemPolicy created = new SystemPolicy();
                    created.setCode(code);
                    created.setCategory(category);
                    created.setName(name);
                    return created;
                });

        if (StringUtils.hasText(name)) {
            policy.setName(name);
        }
        if (StringUtils.hasText(category)) {
            policy.setCategory(category);
        }
        if (valueText != null) {
            policy.setValueText(valueText);
        }
        policy.setValueJsonb(valueJsonb);
        policy.setUpdatedBy(actorId);
        return systemPolicyRepository.save(policy);
    }

    @Transactional
    public SystemPolicy updateJson(String code, JsonNode valueJsonb, UUID actorId, Consumer<SystemPolicy> mutator) {
        SystemPolicy policy = systemPolicyRepository.findByCode(code)
                .orElseThrow(() -> new AppException(
                        "ADM_POLICY_NOT_FOUND",
                        "System policy not found: " + code,
                        HttpStatus.NOT_FOUND));
        if (mutator != null) {
            mutator.accept(policy);
        }
        policy.setValueJsonb(valueJsonb);
        policy.setUpdatedBy(actorId);
        return systemPolicyRepository.save(policy);
    }
}
