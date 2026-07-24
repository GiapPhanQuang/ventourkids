package com.ventourkids.management.operationplan.entity;

/** Trạng thái task chuẩn bị (EDS-002 §2). NOT_APPLICABLE dùng cho task "nếu có" hoá ra không cần. */
public enum OperationPrepTaskStatus {
    TODO,
    IN_PROGRESS,
    DONE,
    NOT_APPLICABLE
}
