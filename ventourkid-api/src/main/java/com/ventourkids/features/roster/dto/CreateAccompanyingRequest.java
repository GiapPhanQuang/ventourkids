package com.ventourkids.features.roster.dto;

import com.ventourkids.features.roster.entity.AccompanyingParticipantRole;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** Thêm tay 1 người lớn đi kèm (không qua import Excel) — vd HDV không thuộc biên chế công ty. */
public class CreateAccompanyingRequest {
    @NotNull
    private AccompanyingParticipantRole participantRole;

    @NotBlank
    private String fullName;

    private String phone;

    private String assignedClassName;

    public AccompanyingParticipantRole getParticipantRole() {
        return participantRole;
    }

    public void setParticipantRole(AccompanyingParticipantRole participantRole) {
        this.participantRole = participantRole;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getAssignedClassName() {
        return assignedClassName;
    }

    public void setAssignedClassName(String assignedClassName) {
        this.assignedClassName = assignedClassName;
    }
}
