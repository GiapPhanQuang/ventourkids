package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.SystemAlert;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SystemAlertRepository extends JpaRepository<SystemAlert, String> {
}
