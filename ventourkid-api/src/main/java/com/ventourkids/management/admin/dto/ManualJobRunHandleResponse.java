package com.ventourkids.management.admin.dto;

import java.util.List;
import java.util.UUID;

public record ManualJobRunHandleResponse(
        UUID runId,
        String jobKey,
        String status,
        UUID operationPlanId,
        List<ManualJobRunResponse> jobs,
        String message
) {
    public static final String STARTED = "STARTED";
    public static final String SUCCEEDED = "SUCCEEDED";
    public static final String FAILED = "FAILED";
}
