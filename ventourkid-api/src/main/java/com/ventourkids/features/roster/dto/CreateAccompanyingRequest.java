package com.ventourkids.features.roster.dto;

import com.ventourkids.features.roster.entity.AccompanyingParticipantRole;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/** Thêm tay 1 người lớn đi kèm (không qua import Excel) — vd HDV không thuộc biên chế công ty. */
public class CreateAccompanyingRequest {
    @NotNull
    private AccompanyingParticipantRole participantRole;

    @NotBlank
    @Size(max = 160)
    private String fullName;

    @Pattern(regexp = "^$|^\\+?[0-9]{9,15}$")
    private String phone;

    @Size(max = 255)
    private String email;

    @Size(max = 80)
    private String assignedClassName;

    private UUID operationVehicleId;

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

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getAssignedClassName() {
        return assignedClassName;
    }

    public void setAssignedClassName(String assignedClassName) {
        this.assignedClassName = assignedClassName;
    }

    public UUID getOperationVehicleId() {
        return operationVehicleId;
    }

    public void setOperationVehicleId(UUID operationVehicleId) {
        this.operationVehicleId = operationVehicleId;
    }
}
