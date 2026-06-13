package com.ktbms.iam.domain.entity;

import jakarta.persistence.*;
import lombok.*;

import java.util.UUID;

/** Reference table for roles (PARENT, ADMIN, TOUR_GUIDE, etc.) */
@Entity
@Table(name = "roles")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Role {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, unique = true)
    private String code;

    @Column(nullable = false)
    private String name;
}
