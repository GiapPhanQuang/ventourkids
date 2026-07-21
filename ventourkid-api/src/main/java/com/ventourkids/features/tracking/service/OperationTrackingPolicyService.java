package com.ventourkids.features.tracking.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class OperationTrackingPolicyService {

    @PersistenceContext
    private EntityManager entityManager;

    public String getTrackingPolicyJson(UUID operationPlanId) {
        Object result = entityManager.createNativeQuery(
                        "SELECT tracking_policy::text FROM operation_plans WHERE id = :planId")
                .setParameter("planId", operationPlanId)
                .getSingleResult();
        return result != null ? result.toString() : "{}";
    }

    @Transactional
    public void updateTrackingPolicyJson(UUID operationPlanId, String policyJson) {
        entityManager.createNativeQuery(
                        "UPDATE operation_plans SET tracking_policy = :policyJson::jsonb WHERE id = :planId")
                .setParameter("policyJson", policyJson)
                .setParameter("planId", operationPlanId)
                .executeUpdate();
    }
}
