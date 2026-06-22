package com.ventourkids.security.permission;

public enum AccountPermission {
    PROFILE_READ,
    PROFILE_UPDATE,
    DATA_ANONYMIZATION_REQUEST,
    DATA_ANONYMIZATION_APPROVE,
    ACCOUNT_MANAGE;

    public String authority() {
        return name();
    }
}
