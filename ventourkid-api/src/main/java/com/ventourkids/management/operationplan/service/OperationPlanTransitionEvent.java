package com.ventourkids.management.operationplan.service;

/** Events driving OperationPlan.status (EDS-002 §3 state diagram). */
public enum OperationPlanTransitionEvent {
    CLAIM,
    SUBMIT,
    RETURN,
    APPROVE,
    LOCK,
    START,
    COMPLETE,
    CANCEL
}
