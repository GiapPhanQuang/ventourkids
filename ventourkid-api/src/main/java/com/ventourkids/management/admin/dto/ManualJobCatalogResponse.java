package com.ventourkids.management.admin.dto;

import java.util.List;

public record ManualJobCatalogResponse(
        boolean developerModeEnabled,
        List<ManualJobDescriptor> jobs
) {
    public record ManualJobDescriptor(String key, String label, String description) {
    }
}
