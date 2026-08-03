package com.ventourkids.features.booking.dto;

import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * Creates a contract shell ready for signed-PDF upload (default), or optionally a legacy draft
 * from {@code contractTemplateId} / explicit {@code content}. The signed scan is attached via
 * {@code ContractService#attachSignedFile}.
 */
public class CreateContractRequest {
    private UUID contractTemplateId;

    @Size(max = 20000)
    private String content;

    public UUID getContractTemplateId() {
        return contractTemplateId;
    }

    public void setContractTemplateId(UUID contractTemplateId) {
        this.contractTemplateId = contractTemplateId;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }
}
