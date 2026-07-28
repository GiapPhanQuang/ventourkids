package com.ventourkids.features.roster.entity;

import com.ventourkids.features.roster.service.AesStringConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * 1:1 medical / food-allergy profile for a roster student (G17). Sensitive strings are AES-encrypted.
 */
@Entity
@Table(name = "roster_student_medical")
public class RosterStudentMedical {

    @Id
    @Column(name = "roster_student_id")
    private UUID rosterStudentId;

    @Column(name = "has_medical_condition", nullable = false)
    private boolean hasMedicalCondition;

    @Enumerated(EnumType.STRING)
    @Column(name = "severity", nullable = false, length = 16)
    private MedicalSeverity severity = MedicalSeverity.NONE;

    @Convert(converter = AesStringConverter.class)
    @Column(name = "food_allergies_encrypted", length = 1000)
    private String foodAllergiesEncrypted;

    @Convert(converter = AesStringConverter.class)
    @Column(name = "other_allergies_encrypted", length = 1000)
    private String otherAllergiesEncrypted;

    @Convert(converter = AesStringConverter.class)
    @Column(name = "chronic_conditions_encrypted", length = 1000)
    private String chronicConditionsEncrypted;

    @Convert(converter = AesStringConverter.class)
    @Column(name = "medications_encrypted", length = 1000)
    private String medicationsEncrypted;

    @Convert(converter = AesStringConverter.class)
    @Column(name = "dietary_restrictions_encrypted", length = 1000)
    private String dietaryRestrictionsEncrypted;

    @Convert(converter = AesStringConverter.class)
    @Column(name = "emergency_note_encrypted", length = 1000)
    private String emergencyNoteEncrypted;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "updated_by")
    private UUID updatedBy;

    @PrePersist
    @PreUpdate
    void touch() {
        updatedAt = Instant.now();
    }

    public void anonymize() {
        hasMedicalCondition = false;
        severity = MedicalSeverity.NONE;
        foodAllergiesEncrypted = null;
        otherAllergiesEncrypted = null;
        chronicConditionsEncrypted = null;
        medicationsEncrypted = null;
        dietaryRestrictionsEncrypted = null;
        emergencyNoteEncrypted = null;
        updatedAt = Instant.now();
    }

    public UUID getRosterStudentId() {
        return rosterStudentId;
    }

    public void setRosterStudentId(UUID rosterStudentId) {
        this.rosterStudentId = rosterStudentId;
    }

    public boolean isHasMedicalCondition() {
        return hasMedicalCondition;
    }

    public void setHasMedicalCondition(boolean hasMedicalCondition) {
        this.hasMedicalCondition = hasMedicalCondition;
    }

    public MedicalSeverity getSeverity() {
        return severity;
    }

    public void setSeverity(MedicalSeverity severity) {
        this.severity = severity != null ? severity : MedicalSeverity.NONE;
    }

    public String getFoodAllergies() {
        return foodAllergiesEncrypted;
    }

    public void setFoodAllergies(String foodAllergies) {
        this.foodAllergiesEncrypted = blankToNull(foodAllergies);
    }

    public String getOtherAllergies() {
        return otherAllergiesEncrypted;
    }

    public void setOtherAllergies(String otherAllergies) {
        this.otherAllergiesEncrypted = blankToNull(otherAllergies);
    }

    public String getChronicConditions() {
        return chronicConditionsEncrypted;
    }

    public void setChronicConditions(String chronicConditions) {
        this.chronicConditionsEncrypted = blankToNull(chronicConditions);
    }

    public String getMedications() {
        return medicationsEncrypted;
    }

    public void setMedications(String medications) {
        this.medicationsEncrypted = blankToNull(medications);
    }

    public String getDietaryRestrictions() {
        return dietaryRestrictionsEncrypted;
    }

    public void setDietaryRestrictions(String dietaryRestrictions) {
        this.dietaryRestrictionsEncrypted = blankToNull(dietaryRestrictions);
    }

    public String getEmergencyNote() {
        return emergencyNoteEncrypted;
    }

    public void setEmergencyNote(String emergencyNote) {
        this.emergencyNoteEncrypted = blankToNull(emergencyNote);
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public UUID getUpdatedBy() {
        return updatedBy;
    }

    public void setUpdatedBy(UUID updatedBy) {
        this.updatedBy = updatedBy;
    }

    public boolean hasFoodAllergySignal() {
        return foodAllergiesEncrypted != null && !foodAllergiesEncrypted.isBlank();
    }

    public boolean isCritical() {
        return severity == MedicalSeverity.CRITICAL;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
