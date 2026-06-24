package com.ventourkids.features.tracking.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;
import java.time.Instant;

@Data
@Entity
@Table(name = "system_alert")
public class SystemAlert {
    @Id
    private String id;
    private String type;
    private String relatedEntityId;
    private String severity;
    private String message;
    private Instant createdAt;
}
