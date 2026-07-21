package com.ventourkids.features.booking.entity;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.UUID;

/**
 * Contract template clause stored as JSONB on {@code contract_templates.clauses}.
 * No longer a separate DB entity (table dropped).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class ContractTemplateClause {

    private UUID id;
    private int sortOrder;
    private String heading;
    private String body;
    private boolean editable;
    private boolean required = true;

    public ContractTemplateClause() {}

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public int getSortOrder() { return sortOrder; }
    public void setSortOrder(int sortOrder) { this.sortOrder = sortOrder; }
    public String getHeading() { return heading; }
    public void setHeading(String heading) { this.heading = heading; }
    public String getBody() { return body; }
    public void setBody(String body) { this.body = body; }
    public boolean isEditable() { return editable; }
    public void setEditable(boolean editable) { this.editable = editable; }
    public boolean isRequired() { return required; }
    public void setRequired(boolean required) { this.required = required; }

    /** Stub — template reference not serialized into JSONB. */
    public void setTemplate(ContractTemplate template) {}
    public ContractTemplate getTemplate() { return null; }
}
