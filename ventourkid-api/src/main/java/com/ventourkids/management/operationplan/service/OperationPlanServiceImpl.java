package com.ventourkids.management.operationplan.service;

import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class OperationPlanServiceImpl implements OperationPlanService {

    private final OperationPlanRepository operationPlanRepository;

    public OperationPlanServiceImpl(OperationPlanRepository operationPlanRepository) {
        this.operationPlanRepository = operationPlanRepository;
    }

    @Override
    @Transactional
    public OperationPlan ensureForConfirmedBooking(UUID bookingId, UUID bookingVersionId) {
        return operationPlanRepository.findByBookingId(bookingId).orElseGet(() -> createPlan(bookingId, bookingVersionId));
    }

    private OperationPlan createPlan(UUID bookingId, UUID bookingVersionId) {
        OperationPlan plan = new OperationPlan();
        plan.setBookingId(bookingId);
        plan.setBookingVersionId(bookingVersionId);
        plan.setStatus(OperationPlanStatus.PENDING_PLANNING);
        return operationPlanRepository.save(plan);
    }
}
