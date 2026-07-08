package com.ventourkids.features.facevector.repository;

import com.ventourkids.features.facevector.entity.FaceAttendanceMatchLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface FaceAttendanceMatchLogRepository extends JpaRepository<FaceAttendanceMatchLog, UUID> {
}
