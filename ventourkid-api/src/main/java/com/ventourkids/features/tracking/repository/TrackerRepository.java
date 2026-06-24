package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.Tracker;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TrackerRepository extends JpaRepository<Tracker, String> {
}
