package com.ventourkids.features.roster.repository;

import com.ventourkids.features.roster.entity.StudentTourAssignment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface StudentTourAssignmentRepository extends JpaRepository<StudentTourAssignment, UUID> {
    List<StudentTourAssignment> findByStudentIdIn(Collection<UUID> studentIds);
}
