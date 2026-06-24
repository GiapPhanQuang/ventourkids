package com.ventourkids.features.tracking.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;
import java.time.Instant;

@Data
@Entity
@Table(name = "location_history")
public class LocationHistory {
    @Id
    private String id;
    private String targetId;
    private String targetType;
    private Double lat;
    private Double lng;
    private Double accuracy;
    private Instant recordedAt;
}
