package com.ventourkids.management.operationplan.entity;

import com.fasterxml.jackson.annotation.JsonCreator;

/** Phân loại task chuẩn bị (EDS-002 §2 comment cột category). */
public enum OperationPrepTaskCategory {
    MEAL,
    TICKET,
    GIFT,
    STAFF,
    MEDIA,
    EXPERIENCE,
    OTHER;

    @JsonCreator
    public static OperationPrepTaskCategory fromString(String value) {
        if (value == null) {
            return OTHER;
        }
        try {
            return OperationPrepTaskCategory.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return OTHER;
        }
    }
}

