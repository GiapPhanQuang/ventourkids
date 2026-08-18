package com.ventourkids.features.booking.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import com.ventourkids.management.activity.entity.ActivityKind;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Proposal/quotation input for Sales. Core fields: student count, pricing, deposit %,
 * optional notes, and itinerary. Xe / HDV / tracker are handled later in operation plan
 * (roster import, manual assignment) — not captured at proposal time.
 */
public class CreateProposalRequest {
    @Min(0)
    private int numberOfStudents;

    @Min(0)
    private int numberOfTeachers;

    @Min(0)
    private int numberOfParents;

    @Min(0)
    private int numberOfTourGuides;

    @NotNull
    @Positive
    private BigDecimal pricePerStudent;

    /** Deposit as a percentage greater than 0 and at most 100; computed server-side. */
    @NotNull
    @Positive
    @DecimalMax("100")
    private BigDecimal depositPercent;

    private String otherInfo;

    /** Itinerary activities selected for this proposal (may be empty). */
    @Valid
    private List<ItineraryItem> itineraryItems;

    /** One itinerary slot. NORMAL references catalog activity; PICKUP/DROPOFF are school slots. */
    public static class ItineraryItem {
        private ActivityKind kind = ActivityKind.NORMAL;

        private UUID activityId;

        /**
         * Bắt buộc cho MỌI kind (kể cả PICKUP/DROPOFF) — lịch trình không được phép thiếu giờ, kể cả
         * ở giai đoạn đề xuất (trước operation plan). FE tự điền mốc mặc định khi thêm hoạt động
         * (giờ cuối +1h / 08:00 ngày tour) — trường này chỉ nên null nếu client có lỗi, không phải
         * một trạng thái hợp lệ cần server tự bù bằng Instant.now().
         */
        @NotNull
        private Instant startDatetime;

        /** Tiêu đề bước lịch trình (align tour_package_itinerary_item — BOOKING-EDS-001 §5.4c). Optional — null → fallback tên Activity. */
        @jakarta.validation.constraints.Size(max = 200)
        private String title;

        private String description;

        public ActivityKind getKind() {
            return kind;
        }

        public void setKind(ActivityKind kind) {
            this.kind = kind;
        }

        public UUID getActivityId() {
            return activityId;
        }

        public void setActivityId(UUID activityId) {
            this.activityId = activityId;
        }

        public Instant getStartDatetime() {
            return startDatetime;
        }

        public void setStartDatetime(Instant startDatetime) {
            this.startDatetime = startDatetime;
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
    }

    public int getNumberOfStudents() {
        return numberOfStudents;
    }

    public void setNumberOfStudents(int numberOfStudents) {
        this.numberOfStudents = numberOfStudents;
    }

    public int getNumberOfTeachers() {
        return numberOfTeachers;
    }

    public void setNumberOfTeachers(int numberOfTeachers) {
        this.numberOfTeachers = numberOfTeachers;
    }

    public int getNumberOfParents() {
        return numberOfParents;
    }

    public void setNumberOfParents(int numberOfParents) {
        this.numberOfParents = numberOfParents;
    }

    public int getNumberOfTourGuides() {
        return numberOfTourGuides;
    }

    public void setNumberOfTourGuides(int numberOfTourGuides) {
        this.numberOfTourGuides = numberOfTourGuides;
    }

    public BigDecimal getPricePerStudent() {
        return pricePerStudent;
    }

    public void setPricePerStudent(BigDecimal pricePerStudent) {
        this.pricePerStudent = pricePerStudent;
    }

    public BigDecimal getDepositPercent() {
        return depositPercent;
    }

    public void setDepositPercent(BigDecimal depositPercent) {
        this.depositPercent = depositPercent;
    }

    public String getOtherInfo() {
        return otherInfo;
    }

    public void setOtherInfo(String otherInfo) {
        this.otherInfo = otherInfo;
    }

    public List<ItineraryItem> getItineraryItems() {
        return itineraryItems;
    }

    public void setItineraryItems(List<ItineraryItem> itineraryItems) {
        this.itineraryItems = itineraryItems;
    }
}
