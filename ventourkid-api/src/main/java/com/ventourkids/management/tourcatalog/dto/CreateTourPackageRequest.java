package com.ventourkids.management.tourcatalog.dto;

import com.ventourkids.management.activity.entity.ActivityKind;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/**
 * Request body for creating a tour package (KTBMS-TOURPACKAGE-EDS-001 §8.2).
 * Gap fields (duration/capacity/price) are optional — publish never hard-requires
 * them (ADR-09 §Consequences).
 *
 * <p>The itinerary is captured inline at creation (mirrors the booking proposal
 * flow {@code CreateProposalRequest}), so a package is built in one submit rather
 * than an empty shell + per-item calls. The list may be empty — ADR-09 never
 * hard-requires an itinerary. Each line carries a {@code kind}: NORMAL lines need
 * an {@code activityId}; PICKUP/DROPOFF are generic anchor slots (time only).</p>
 */
public class CreateTourPackageRequest {

    @NotBlank
    @Size(max = 200)
    private String name;

    @NotBlank
    @Size(max = 100)
    private String targetGrade;

    private String description;

    @Positive
    private Integer durationDays;

    @PositiveOrZero
    private Integer minCapacity;

    @Positive
    private Integer maxCapacity;

    @Positive
    private BigDecimal basePrice;

    /** Itinerary stops entered together with the package (may be empty/null). */
    private List<ItineraryLine> itinerary;

    /** Activity templates created inline in the package draft form. */
    private List<ActivityTemplateLine> activities;

    public static class ActivityTemplateLine {
        @NotBlank
        @Size(max = 100)
        private String clientKey;

        @NotBlank
        @Size(max = 200)
        private String name;

        private String detail;

        private UUID destinationId;

        public String getClientKey() {
            return clientKey;
        }

        public void setClientKey(String clientKey) {
            this.clientKey = clientKey;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getDetail() {
            return detail;
        }

        public void setDetail(String detail) {
            this.detail = detail;
        }

        public UUID getDestinationId() {
            return destinationId;
        }

        public void setDestinationId(UUID destinationId) {
            this.destinationId = destinationId;
        }
    }

    /** One itinerary stop at create time — same shape as {@code AddItineraryItemRequest}. */
    public static class ItineraryLine {
        /** Defaults to NORMAL when omitted. */
        private ActivityKind kind;
        @Min(1)
        private Integer dayNo = 1;
        private LocalTime timeOfDay;
        @Size(max = 200)
        private String title;
        private String description;
        private Integer sortOrder;
        /** Required only for NORMAL; ignored for PICKUP/DROPOFF. */
        private UUID activityId;
        /** References an inline activity template from {@link #activities}. */
        private String activityClientKey;

        public ActivityKind getKind() {
            return kind;
        }

        public void setKind(ActivityKind kind) {
            this.kind = kind;
        }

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

        public UUID getActivityId() {
            return activityId;
        }

        public void setActivityId(UUID activityId) {
            this.activityId = activityId;
        }

        public String getActivityClientKey() {
            return activityClientKey;
        }

        public void setActivityClientKey(String activityClientKey) {
            this.activityClientKey = activityClientKey;
        }
    }

    public List<ActivityTemplateLine> getActivities() {
        return activities;
    }

    public void setActivities(List<ActivityTemplateLine> activities) {
        this.activities = activities;
    }

    public List<ItineraryLine> getItinerary() {
        return itinerary;
    }

    public void setItinerary(List<ItineraryLine> itinerary) {
        this.itinerary = itinerary;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getTargetGrade() {
        return targetGrade;
    }

    public void setTargetGrade(String targetGrade) {
        this.targetGrade = targetGrade;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Integer getDurationDays() {
        return durationDays;
    }

    public void setDurationDays(Integer durationDays) {
        this.durationDays = durationDays;
    }

    public Integer getMinCapacity() {
        return minCapacity;
    }

    public void setMinCapacity(Integer minCapacity) {
        this.minCapacity = minCapacity;
    }

    public Integer getMaxCapacity() {
        return maxCapacity;
    }

    public void setMaxCapacity(Integer maxCapacity) {
        this.maxCapacity = maxCapacity;
    }

    public BigDecimal getBasePrice() {
        return basePrice;
    }

    public void setBasePrice(BigDecimal basePrice) {
        this.basePrice = basePrice;
    }
}
