package com.ventourkids.management.operationplan.entity;

import com.fasterxml.jackson.annotation.JsonCreator;

/** Trạng thái task chuẩn bị (EDS-002 §2). NOT_APPLICABLE dùng cho task "nếu có" hoá ra không cần. */
public enum OperationPrepTaskStatus {
    TODO,
    IN_PROGRESS,
    DONE,
    NOT_APPLICABLE;

    @JsonCreator
    public static OperationPrepTaskStatus fromString(String value) {
        if (value == null) {
            return TODO;
        }
        try {
            return OperationPrepTaskStatus.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return TODO;
        }
    }
}

