package com.ventourkids.management.operationplan.entity;

import com.fasterxml.jackson.annotation.JsonCreator;

/** Nguồn gốc task chuẩn bị — SEEDED tự động từ service line item, MANUAL do operator tự thêm. */
public enum OperationPrepTaskSource {
    SEEDED,
    MANUAL;

    @JsonCreator
    public static OperationPrepTaskSource fromString(String value) {
        if (value == null) {
            return MANUAL;
        }
        try {
            return OperationPrepTaskSource.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return MANUAL;
        }
    }
}

