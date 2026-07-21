package com.ventourkids.features.booking.dto;

import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * Sale sửa nội dung điều khoản khi hợp đồng còn DRAFT (ContractTemplateClause.editable — đã có sẵn
 * trong model từ ADR-ALT-03, chưa từng có endpoint dùng tới). Danh sách khớp theo thứ tự với
 * {@code Contract.clauses} hiện có (không thêm/bớt điều khoản, chỉ sửa chữ). Điều khoản
 * {@code editable=false} gửi lên khác nội dung hiện tại → lỗi.
 */
public class UpdateContractClausesRequest {
    @NotNull
    private List<String> clauseBodies;

    public List<String> getClauseBodies() {
        return clauseBodies;
    }

    public void setClauseBodies(List<String> clauseBodies) {
        this.clauseBodies = clauseBodies;
    }
}
