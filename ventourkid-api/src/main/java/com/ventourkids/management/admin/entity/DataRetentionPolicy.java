package com.ventourkids.management.admin.entity;

import java.time.Instant;
import java.util.UUID;

/**
 * Data retention policy — table {@code data_retention_policies} dropped.
 * Policies are now stored via {@code system_policies} (category=RETENTION).
 * Stub retained for compile and AdminManagementService compatibility.
 */
public class DataRetentionPolicy {

    private UUID id;
    private String code;
    private String name;
    private Integer retentionDays;
    private ExpirationAction expirationAction;
    private String description;
    private UUID updatedBy;
    private Instant createdAt = Instant.now();
    private Instant updatedAt = Instant.now();

    public UUID getId() { return id; }

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public Integer getRetentionDays() { return retentionDays; }
    public void setRetentionDays(Integer retentionDays) { this.retentionDays = retentionDays; }

    public ExpirationAction getExpirationAction() { return expirationAction; }
    public void setExpirationAction(ExpirationAction expirationAction) { this.expirationAction = expirationAction; }

    public String getDescription() { return description; }

    public UUID getUpdatedBy() { return updatedBy; }
    public void setUpdatedBy(UUID updatedBy) { this.updatedBy = updatedBy; }

    public Instant getUpdatedAt() { return updatedAt; }
}
