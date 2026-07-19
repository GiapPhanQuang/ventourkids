package com.ventourkids.features.tracking.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "telemetry_events")
public class TelemetryEvent {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "device_id", nullable = false)
    private GpsDevice device;

    private UUID assignmentId;
    private UUID credentialId;
    private UUID bootId;
    private UUID eventId;
    private Long sequenceNo;
    private Integer protocolVersion = 1;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TelemetryEventType eventType = TelemetryEventType.POSITION;

    @Column(nullable = false, length = 96)
    private String nonceHash;

    @Column(nullable = false, length = 96)
    private String signatureHash;

    @Column(precision = 9, scale = 6)
    private BigDecimal latitude;

    @Column(precision = 9, scale = 6)
    private BigDecimal longitude;

    private BigDecimal accuracyMeters;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SourceType sourceType;

    private Integer batteryLevel;
    private Integer signalQuality;
    private BigDecimal speedKph;
    private BigDecimal headingDegrees;
    private BigDecimal altitudeMeters;
    private String firmwareVersion;
    private boolean buffered;
    private BigDecimal filteredLatitude;
    private BigDecimal filteredLongitude;
    private BigDecimal derivedSpeedKph;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private TelemetryQualityStatus qualityStatus = TelemetryQualityStatus.UNPROCESSED;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private String qualityFlags = "[]";

    private Instant processedAt;

    @Column(nullable = false)
    private Instant recordedAt;

    @Column(nullable = false)
    private Instant receivedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private IngestionSource ingestionSource;

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public GpsDevice getDevice() {
        return device;
    }

    public void setDevice(GpsDevice device) {
        this.device = device;
    }

    public UUID getAssignmentId() {
        return assignmentId;
    }

    public void setAssignmentId(UUID assignmentId) {
        this.assignmentId = assignmentId;
    }

    public UUID getCredentialId() {
        return credentialId;
    }

    public void setCredentialId(UUID credentialId) {
        this.credentialId = credentialId;
    }

    public UUID getBootId() {
        return bootId;
    }

    public void setBootId(UUID bootId) {
        this.bootId = bootId;
    }

    public Integer getProtocolVersion() {
        return protocolVersion;
    }

    public void setProtocolVersion(Integer protocolVersion) {
        this.protocolVersion = protocolVersion;
    }

    public TelemetryEventType getEventType() {
        return eventType;
    }

    public void setEventType(TelemetryEventType eventType) {
        this.eventType = eventType;
    }

    public UUID getEventId() {
        return eventId;
    }

    public void setEventId(UUID eventId) {
        this.eventId = eventId;
    }

    public Long getSequenceNo() {
        return sequenceNo;
    }

    public void setSequenceNo(Long sequenceNo) {
        this.sequenceNo = sequenceNo;
    }

    public String getNonceHash() {
        return nonceHash;
    }

    public void setNonceHash(String nonceHash) {
        this.nonceHash = nonceHash;
    }

    public String getSignatureHash() {
        return signatureHash;
    }

    public void setSignatureHash(String signatureHash) {
        this.signatureHash = signatureHash;
    }

    public BigDecimal getLatitude() {
        return latitude;
    }

    public void setLatitude(BigDecimal latitude) {
        this.latitude = latitude;
    }

    public BigDecimal getLongitude() {
        return longitude;
    }

    public void setLongitude(BigDecimal longitude) {
        this.longitude = longitude;
    }

    public BigDecimal getAccuracyMeters() {
        return accuracyMeters;
    }

    public void setAccuracyMeters(BigDecimal accuracyMeters) {
        this.accuracyMeters = accuracyMeters;
    }

    public SourceType getSourceType() {
        return sourceType;
    }

    public void setSourceType(SourceType sourceType) {
        this.sourceType = sourceType;
    }

    public Integer getBatteryLevel() {
        return batteryLevel;
    }

    public void setBatteryLevel(Integer batteryLevel) {
        this.batteryLevel = batteryLevel;
    }

    public Integer getSignalQuality() {
        return signalQuality;
    }

    public void setSignalQuality(Integer signalQuality) {
        this.signalQuality = signalQuality;
    }

    public BigDecimal getSpeedKph() {
        return speedKph;
    }

    public void setSpeedKph(BigDecimal speedKph) {
        this.speedKph = speedKph;
    }

    public BigDecimal getHeadingDegrees() {
        return headingDegrees;
    }

    public void setHeadingDegrees(BigDecimal headingDegrees) {
        this.headingDegrees = headingDegrees;
    }

    public BigDecimal getAltitudeMeters() {
        return altitudeMeters;
    }

    public void setAltitudeMeters(BigDecimal altitudeMeters) {
        this.altitudeMeters = altitudeMeters;
    }

    public String getFirmwareVersion() {
        return firmwareVersion;
    }

    public void setFirmwareVersion(String firmwareVersion) {
        this.firmwareVersion = firmwareVersion;
    }

    public boolean isBuffered() {
        return buffered;
    }

    public void setBuffered(boolean buffered) {
        this.buffered = buffered;
    }

    public BigDecimal getFilteredLatitude() {
        return filteredLatitude;
    }

    public void setFilteredLatitude(BigDecimal filteredLatitude) {
        this.filteredLatitude = filteredLatitude;
    }

    public BigDecimal getFilteredLongitude() {
        return filteredLongitude;
    }

    public void setFilteredLongitude(BigDecimal filteredLongitude) {
        this.filteredLongitude = filteredLongitude;
    }

    public BigDecimal getDerivedSpeedKph() {
        return derivedSpeedKph;
    }

    public void setDerivedSpeedKph(BigDecimal derivedSpeedKph) {
        this.derivedSpeedKph = derivedSpeedKph;
    }

    public TelemetryQualityStatus getQualityStatus() {
        return qualityStatus;
    }

    public void setQualityStatus(TelemetryQualityStatus qualityStatus) {
        this.qualityStatus = qualityStatus;
    }

    public String getQualityFlags() {
        return qualityFlags;
    }

    public void setQualityFlags(String qualityFlags) {
        this.qualityFlags = qualityFlags;
    }

    public Instant getProcessedAt() {
        return processedAt;
    }

    public void setProcessedAt(Instant processedAt) {
        this.processedAt = processedAt;
    }

    public Instant getRecordedAt() {
        return recordedAt;
    }

    public void setRecordedAt(Instant recordedAt) {
        this.recordedAt = recordedAt;
    }

    public Instant getReceivedAt() {
        return receivedAt;
    }

    public void setReceivedAt(Instant receivedAt) {
        this.receivedAt = receivedAt;
    }

    public IngestionSource getIngestionSource() {
        return ingestionSource;
    }

    public void setIngestionSource(IngestionSource ingestionSource) {
        this.ingestionSource = ingestionSource;
    }
}
