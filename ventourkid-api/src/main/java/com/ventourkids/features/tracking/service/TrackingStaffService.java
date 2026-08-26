package com.ventourkids.features.tracking.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.dto.TrackingContractDto.StaffClaimResponse;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TrackingStaffService {

    private final OperationPlanRepository operationPlanRepository;
    private final ObjectMapper objectMapper;

    @Transactional
    public StaffClaimResponse claim(UUID operationPlanId, UUID accountId, String role) {
        OperationPlan plan = operationPlanRepository.findById(operationPlanId)
                .orElseThrow(() -> new AppException("OP-001", "Operation plan not found", HttpStatus.NOT_FOUND));
        try {
            ArrayNode staff = parseStaffArray(staffToJson(plan.getStaff()));
            boolean exists = false;
            for (JsonNode node : staff) {
                if (accountId.toString().equals(text(node, "accountId"))) {
                    exists = true;
                    ((ObjectNode) node).put("role", role);
                    ((ObjectNode) node).put("claimedAt", Instant.now().toString());
                    ((ObjectNode) node).put("active", true);
                    break;
                }
            }
            if (!exists) {
                ObjectNode entry = objectMapper.createObjectNode();
                entry.put("accountId", accountId.toString());
                entry.put("role", role);
                entry.put("claimedAt", Instant.now().toString());
                entry.put("active", true);
                staff.add(entry);
            }
            plan.setStaff(jsonToStaff(staff));
            operationPlanRepository.save(plan);
        } catch (RuntimeException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to update operation staff", exception);
        }
        return StaffClaimResponse.builder()
                .operationPlanId(operationPlanId)
                .accountId(accountId)
                .role(role)
                .claimedAt(Instant.now())
                .build();
    }

    public String listStaffJson(UUID operationPlanId) {
        return operationPlanRepository.findById(operationPlanId)
                .map(plan -> staffToJson(plan.getStaff()))
                .orElse("[]");
    }

    private String staffToJson(List<Map<String, Object>> staff) {
        try {
            List<Map<String, Object>> value = staff == null ? List.of() : staff;
            return objectMapper.writeValueAsString(value);
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to serialize operation staff", exception);
        }
    }

    private List<Map<String, Object>> jsonToStaff(ArrayNode staff) throws Exception {
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> parsed = objectMapper.convertValue(staff, List.class);
        if (parsed == null) {
            return new ArrayList<>();
        }
        List<Map<String, Object>> normalized = new ArrayList<>(parsed.size());
        for (Map<String, Object> entry : parsed) {
            normalized.add(entry == null ? new HashMap<>() : new HashMap<>(entry));
        }
        return normalized;
    }

    private ArrayNode parseStaffArray(String staffJson) throws Exception {
        JsonNode node = objectMapper.readTree(staffJson == null || staffJson.isBlank() ? "[]" : staffJson);
        if (node.isArray()) {
            return (ArrayNode) node;
        }
        return objectMapper.createArrayNode();
    }

    private String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }
}
