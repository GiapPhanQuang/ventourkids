package com.ventourkids.features.authorization.service;

import com.ventourkids.features.authorization.entity.AuthorizationScope;
import com.ventourkids.features.authorization.repository.AuthorizationRecordRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.UUID;

/**
 * Shared consent gate. Only {@link AuthorizationScope#FACE_ATTENDANCE} is parental opt-in;
 * GPS / media / livestream are mandatory tour terms and always pass.
 */
@Service
public class ConsentGateService {

    private final AuthorizationRecordRepository authorizationRecordRepository;

    public ConsentGateService(AuthorizationRecordRepository authorizationRecordRepository) {
        this.authorizationRecordRepository = authorizationRecordRepository;
    }

    @Transactional(readOnly = true)
    public boolean isAuthorized(UUID operationPlanId, UUID rosterStudentId, AuthorizationScope scope) {
        if (operationPlanId == null || rosterStudentId == null || scope == null) {
            return false;
        }
        if (scope != AuthorizationScope.FACE_ATTENDANCE) {
            return true;
        }
        return authorizationRecordRepository.isAuthorized(operationPlanId, rosterStudentId, scope);
    }

    @Transactional(readOnly = true)
    public boolean anyAuthorized(UUID operationPlanId, Collection<UUID> rosterStudentIds, AuthorizationScope scope) {
        if (operationPlanId == null || rosterStudentIds == null || rosterStudentIds.isEmpty() || scope == null) {
            return false;
        }
        if (scope != AuthorizationScope.FACE_ATTENDANCE) {
            return true;
        }
        return !authorizationRecordRepository
                .findAuthorizedStudents(operationPlanId, rosterStudentIds, scope)
                .isEmpty();
    }
}
