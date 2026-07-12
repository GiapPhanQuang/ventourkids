package com.ventourkids.features.booking.entity;

/**
 * Snapshot một điều khoản trong Contract (lưu JSONB, ADR-ALT-03). Body giữ NGUYÊN
 * {{placeholder}} — chỉ render lúc xuất file; nhờ vậy "sale có sửa điều khoản không?"
 * là phép so sánh chuỗi với clause gốc của template version, không dính giá trị merge.
 * POJO thuần (no-args ctor + getter/setter) để Hibernate/Jackson serialize JSONB.
 */
public class ContractClauseSnapshot {

    private int sortOrder;
    private String heading;
    private String body;
    private boolean editable;
    private boolean required;

    public ContractClauseSnapshot() {
    }

    public ContractClauseSnapshot(int sortOrder, String heading, String body, boolean editable, boolean required) {
        this.sortOrder = sortOrder;
        this.heading = heading;
        this.body = body;
        this.editable = editable;
        this.required = required;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(int sortOrder) {
        this.sortOrder = sortOrder;
    }

    public String getHeading() {
        return heading;
    }

    public void setHeading(String heading) {
        this.heading = heading;
    }

    public String getBody() {
        return body;
    }

    public void setBody(String body) {
        this.body = body;
    }

    public boolean isEditable() {
        return editable;
    }

    public void setEditable(boolean editable) {
        this.editable = editable;
    }

    public boolean isRequired() {
        return required;
    }

    public void setRequired(boolean required) {
        this.required = required;
    }
}
