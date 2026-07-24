package com.ventourkids.features.identity.entity;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Catalog-only permission descriptor. No longer a DB entity — permissions are stored as
 * code lists on {@code roles.permissions} (jsonb). Stable UUIDs are derived from code via UUID v3.
 */
public class Permission {

    private UUID id;
    private String code;
    private String name;
    private String description;

    public Permission() {}

    public Permission(String code, String name, String description) {
        this.code = code;
        this.name = name;
        this.description = description;
        this.id = stableId(code);
    }

    /** Deterministic UUID from permission code — stable across restarts. */
    public static UUID stableId(String code) {
        return UUID.nameUUIDFromBytes(("perm:" + code).getBytes(StandardCharsets.UTF_8));
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
}
