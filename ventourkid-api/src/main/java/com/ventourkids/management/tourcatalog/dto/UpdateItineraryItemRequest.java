package com.ventourkids.management.tourcatalog.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

import java.time.LocalTime;

/**
 * Partial update for an existing package itinerary stop.
 * Null fields are left unchanged. Kind/activity are fixed after create
 * (delete + re-add to change those).
 */
public class UpdateItineraryItemRequest {

    @Min(1)
    private Integer dayNo;

    private LocalTime timeOfDay;

    @Size(max = 200)
    private String title;

    private String description;

    private Integer sortOrder;

    public Integer getDayNo() {
        return dayNo;
    }

    public void setDayNo(Integer dayNo) {
        this.dayNo = dayNo;
    }

    public LocalTime getTimeOfDay() {
        return timeOfDay;
    }

    public void setTimeOfDay(LocalTime timeOfDay) {
        this.timeOfDay = timeOfDay;
    }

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

    public Integer getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(Integer sortOrder) {
        this.sortOrder = sortOrder;
    }
}
