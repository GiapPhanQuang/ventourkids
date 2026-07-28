package com.ventourkids.management.operationplan.dto;

/**
 * Body for locking the student roster. OFFLINE / no School Rep account requires phone attestation.
 */
public class LockRosterRequest {
    private Boolean schoolConfirmedViaPhone;
    private String confirmationNote;

    public Boolean getSchoolConfirmedViaPhone() {
        return schoolConfirmedViaPhone;
    }

    public void setSchoolConfirmedViaPhone(Boolean schoolConfirmedViaPhone) {
        this.schoolConfirmedViaPhone = schoolConfirmedViaPhone;
    }

    public String getConfirmationNote() {
        return confirmationNote;
    }

    public void setConfirmationNote(String confirmationNote) {
        this.confirmationNote = confirmationNote;
    }
}
