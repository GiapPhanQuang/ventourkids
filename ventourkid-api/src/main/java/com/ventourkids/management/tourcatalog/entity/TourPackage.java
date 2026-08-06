package com.ventourkids.management.tourcatalog.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.ventourkids.common.util.AutoTranslationUtil;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Reusable tour package (ADR-09, KTBMS-TOURPACKAGE-EDS-001 §5.3). Maps the ERD
 * table {@code tour_packages}.
 *
 * <p>Deliberately has NO single "destination" field — destinations are derived
 * through itinerary items → activity → destination (multi-destination by
 * design). {@code createdByStaffProfileId}/{@code updatedByStaffProfileId} are
 * raw UUIDs (cross-context reference to Identity, Booking/ADR-02 pattern).</p>
 *
 * <p>{@code durationDays}/{@code minCapacity}/{@code maxCapacity}/{@code basePrice}
 * are gap fields — not in the ERD, confirmed independently by the UI prototype
 * and SRS UC-OPS-15/UC-PUB-03/04 (Confidence: Trung bình, ADR-09 §Context).</p>
 */
@Entity
@Table(name = "tour_packages")
public class TourPackage {
    @Id
    private UUID id;

    @Column(nullable = false, length = 200)
    private String name;

    @Column(name = "target_grade", length = 100)
    private String targetGrade;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "duration_days")
    private Integer durationDays;

    @Column(name = "min_capacity")
    private Integer minCapacity;

    @Column(name = "max_capacity")
    private Integer maxCapacity;

    @Column(name = "base_price", precision = 14, scale = 2)
    private BigDecimal basePrice;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TourPackageStatus status = TourPackageStatus.DRAFT;

    @Column(name = "created_by_staff_profile_id", nullable = false)
    private UUID createdByStaffProfileId;

    @Column(name = "updated_by_staff_profile_id")
    private UUID updatedByStaffProfileId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "name_i18n", columnDefinition = "jsonb")
    private Map<String, String> nameI18n = new HashMap<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "target_grade_i18n", columnDefinition = "jsonb")
    private Map<String, String> targetGradeI18n = new HashMap<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "description_i18n", columnDefinition = "jsonb")
    private Map<String, String> descriptionI18n = new HashMap<>();

    @OneToMany(mappedBy = "tourPackage", cascade = jakarta.persistence.CascadeType.ALL, orphanRemoval = true)
    private List<TourPackageItineraryItem> itineraryItems = new ArrayList<>();

    /** Tags stored as PostgreSQL text[] array (schema V35+). */
    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(columnDefinition = "text[]")
    private String[] tags = new String[0];

    @PrePersist
    void prePersist() {
        Instant now = Instant.now();
        if (id == null) {
            id = UUID.randomUUID();
        }
        createdAt = now;
        updatedAt = now;
        nameI18n = AutoTranslationUtil.ensure3Languages(name, nameI18n);
        targetGradeI18n = AutoTranslationUtil.ensure3Languages(targetGrade, targetGradeI18n);
        descriptionI18n = AutoTranslationUtil.ensure3Languages(description, descriptionI18n);
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = Instant.now();
        nameI18n = AutoTranslationUtil.ensure3Languages(name, nameI18n);
        targetGradeI18n = AutoTranslationUtil.ensure3Languages(targetGrade, targetGradeI18n);
        descriptionI18n = AutoTranslationUtil.ensure3Languages(description, descriptionI18n);
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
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

    public TourPackageStatus getStatus() {
        return status;
    }

    public void setStatus(TourPackageStatus status) {
        this.status = status;
    }

    public UUID getCreatedByStaffProfileId() {
        return createdByStaffProfileId;
    }

    public void setCreatedByStaffProfileId(UUID createdByStaffProfileId) {
        this.createdByStaffProfileId = createdByStaffProfileId;
    }

    public UUID getUpdatedByStaffProfileId() {
        return updatedByStaffProfileId;
    }

    public void setUpdatedByStaffProfileId(UUID updatedByStaffProfileId) {
        this.updatedByStaffProfileId = updatedByStaffProfileId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public List<TourPackageItineraryItem> getItineraryItems() {
        return itineraryItems;
    }

    public String[] getTags() {
        return tags != null ? tags : new String[0];
    }

    public void setTags(String[] tags) {
        this.tags = tags != null ? tags : new String[0];
    }

    public Map<String, String> getNameI18n() {
        return nameI18n != null ? nameI18n : new HashMap<>();
    }

    public void setNameI18n(Map<String, String> nameI18n) {
        this.nameI18n = nameI18n != null ? nameI18n : new HashMap<>();
    }

    public Map<String, String> getTargetGradeI18n() {
        return targetGradeI18n != null ? targetGradeI18n : new HashMap<>();
    }

    public void setTargetGradeI18n(Map<String, String> targetGradeI18n) {
        this.targetGradeI18n = targetGradeI18n != null ? targetGradeI18n : new HashMap<>();
    }

    public Map<String, String> getDescriptionI18n() {
        return descriptionI18n != null ? descriptionI18n : new HashMap<>();
    }

    public void setDescriptionI18n(Map<String, String> descriptionI18n) {
        this.descriptionI18n = descriptionI18n != null ? descriptionI18n : new HashMap<>();
    }

    public String getLocalizedName(String languageCode) {
        if (languageCode != null && nameI18n != null && nameI18n.containsKey(languageCode.toLowerCase())) {
            String val = nameI18n.get(languageCode.toLowerCase());
            if (val != null && !val.isBlank()) return val;
        }
        return nameI18n != null ? nameI18n.getOrDefault("vi", name) : name;
    }

    public String getLocalizedTargetGrade(String languageCode) {
        if (languageCode != null && targetGradeI18n != null && targetGradeI18n.containsKey(languageCode.toLowerCase())) {
            String val = targetGradeI18n.get(languageCode.toLowerCase());
            if (val != null) return val;
        }
        return targetGradeI18n != null ? targetGradeI18n.getOrDefault("vi", targetGrade) : targetGrade;
    }

    public String getLocalizedDescription(String languageCode) {
        if (languageCode != null && descriptionI18n != null && descriptionI18n.containsKey(languageCode.toLowerCase())) {
            String val = descriptionI18n.get(languageCode.toLowerCase());
            if (val != null) return val;
        }
        return descriptionI18n != null ? descriptionI18n.getOrDefault("vi", description) : description;
    }
}
