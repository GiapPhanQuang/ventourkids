package com.ventourkids.management.operationplan.dto;

/**
 * Kết quả tự động xếp xe theo lớp — best-effort, không phải toàn-hoặc-không: {@code unassignedCount}
 * học sinh còn lại (không đủ chỗ trống) vẫn ở trạng thái chưa xếp xe, operator tự xử lý tiếp thủ công.
 */
public record AutoAssignVehicleResponse(int assignedCount, int unassignedCount) {
}
