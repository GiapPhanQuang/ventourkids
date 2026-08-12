package com.ventourkids.features.authorization.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

/** Batch paper / proxy FACE_ATTENDANCE records from school or Ops staff. */
public class RecordAuthorizationsRequest {

    @NotEmpty
    @Valid
    private List<Item> records;

    private String confirmationNote;

    /** Required when booking needs phone proxy attestation (OFFLINE / unmanaged contact). */
    private Boolean schoolConfirmedViaPhone;

    public List<Item> getRecords() {
        return records;
    }

    public void setRecords(List<Item> records) {
        this.records = records;
    }

    public String getConfirmationNote() {
        return confirmationNote;
    }

    public void setConfirmationNote(String confirmationNote) {
        this.confirmationNote = confirmationNote;
    }

    public Boolean getSchoolConfirmedViaPhone() {
        return schoolConfirmedViaPhone;
    }

    public void setSchoolConfirmedViaPhone(Boolean schoolConfirmedViaPhone) {
        this.schoolConfirmedViaPhone = schoolConfirmedViaPhone;
    }

    public static class Item {
        @NotNull
        private UUID rosterStudentId;

        /** Only FACE_ATTENDANCE is accepted. */
        @NotNull
        private String scope;

        private boolean authorized;

        public UUID getRosterStudentId() {
            return rosterStudentId;
        }

        public void setRosterStudentId(UUID rosterStudentId) {
            this.rosterStudentId = rosterStudentId;
        }

        public String getScope() {
            return scope;
        }

        public void setScope(String scope) {
            this.scope = scope;
        }

        public boolean isAuthorized() {
            return authorized;
        }

        public void setAuthorized(boolean authorized) {
            this.authorized = authorized;
        }
    }
}
