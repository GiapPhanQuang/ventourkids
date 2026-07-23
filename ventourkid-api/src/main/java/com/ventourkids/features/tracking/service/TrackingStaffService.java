package com.ventourkids.features.tracking.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ventourkids.features.tracking.dto.TrackingContractDto.StaffClaimResponse;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TrackingStaffService {

    @PersistenceContext
    private EntityManager entityManager;

    private final ObjectMapper objectMapper;

    @Transactional
    public StaffClaimResponse claim(UUID operationPlanId, UUID accountId, String role) {
        String staffJson = readStaffJson(operationPlanId);
        try {
            ArrayNode staff = parseStaffArray(staffJson);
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
            writeStaffJson(operationPlanId, objectMapper.writeValueAsString(staff));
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
        return readStaffJson(operationPlanId);
    }

    private String readStaffJson(UUID operationPlanId) {
        Object result = entityManager.createNativeQuery(
                        "SELECT COALESCE(staff::text, '[]') FROM operation_plans WHERE id = :planId")
                .setParameter("planId", operationPlanId)
                .getSingleResult();
        return result == null ? "[]" : result.toString();
    }

    private void writeStaffJson(UUID operationPlanId, String staffJson) {
        entityManager.createNativeQuery(
                        "UPDATE operation_plans SET staff = CAST(:staffJson AS jsonb), updated_at = now() WHERE id = :planId")
                .setParameter("staffJson", staffJson)
                .setParameter("planId", operationPlanId)
                .executeUpdate();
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
