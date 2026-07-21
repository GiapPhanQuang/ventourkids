package com.ventourkids.management.operationplan.dto;

import com.ventourkids.management.operationplan.entity.OperationPrepTaskCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Operator thêm task MANUAL (EDS-002 §7) — source luôn MANUAL, SEEDED chỉ tạo qua seed. */
public class CreatePrepTaskRequest {
    @NotBlank
    @Size(max = 200)
    private String title;

    @Size(max = 1000)
    private String description;

    private OperationPrepTaskCategory category;

    private Integer quantity;

    private boolean important;

    private Integer dueOffsetDays;

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public OperationPrepTaskCategory getCategory() {
        return category;
    }

    public void setCategory(OperationPrepTaskCategory category) {
        this.category = category;
    }

    public Integer getQuantity() {
        return quantity;
    }

    public void setQuantity(Integer quantity) {
        this.quantity = quantity;
    }

    public boolean isImportant() {
        return important;
    }

    public void setImportant(boolean important) {
        this.important = important;
    }

    public Integer getDueOffsetDays() {
        return dueOffsetDays;
    }

    public void setDueOffsetDays(Integer dueOffsetDays) {
        this.dueOffsetDays = dueOffsetDays;
    }
}
