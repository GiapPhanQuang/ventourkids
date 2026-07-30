package com.ventourkids.features.roster.dto;

/**
 * Which roster population an upload targets.
 */
public enum RosterImportScope {
    /** Học sinh + PH/GV/GVCN trong cùng file danh sách (không gồm sheet phân xe). */
    STUDENTS,
    /** File người lớn đi kèm tách riêng (header vai trò). */
    ACCOMPANYING,
    /** Sheet/file phân công lớp → xe (Lớp / Số xe / Loại phương tiện). */
    VEHICLE_ASSIGNMENT
}
