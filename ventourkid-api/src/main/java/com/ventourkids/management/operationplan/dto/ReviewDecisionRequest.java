package com.ventourkids.management.operationplan.dto;

import jakarta.validation.constraints.NotNull;

/** TM duyệt/trả lại plan (EDS-002 §3, BR-37). approve=false → IN_REVIEW→PLANNING kèm ghi chú. */
public class ReviewDecisionRequest {
    @NotNull
    private Boolean approve;

    private String note;

    public Boolean getApprove() {
        return approve;
    }

    public void setApprove(Boolean approve) {
        this.approve = approve;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }
}
