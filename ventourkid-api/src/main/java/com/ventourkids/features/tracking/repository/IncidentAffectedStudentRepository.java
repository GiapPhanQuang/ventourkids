package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.IncidentAffectedStudent;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IncidentAffectedStudentRepository
        extends JpaRepository<IncidentAffectedStudent, IncidentAffectedStudent.Key> {
}
