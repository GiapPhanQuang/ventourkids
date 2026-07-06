package com.ventourkids.features.booking.dto;

import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * Creates a Contract DRAFT with no signed file yet — content is generated from the booking's
 * accepted proposal, from a {@code contractTemplateId}, or supplied directly. The signed scan is
 * attached afterwards via a separate call (see ContractService#attachSignedFile), matching the
 * real-world flow: generate content -&gt; print -&gt; sign with the school -&gt; scan -&gt; attach.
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
