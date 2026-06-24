package com.ventourkids.features.tracking.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;
import java.time.Instant;

@Data
@Entity
@Table(name = "tracker")
public class Tracker {
    @Id
    private String id;
    private TrackerState state;
    private Double lastKnownLat;
    private Double lastKnownLng;
    private Instant lastHeartbeat;
    private Integer battery;
}
