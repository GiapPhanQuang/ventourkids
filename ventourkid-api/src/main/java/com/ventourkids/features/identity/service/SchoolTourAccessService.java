package com.ventourkids.features.identity.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.repository.SchoolRepresentativeProfileRepository;
import com.ventourkids.features.identity.repository.SchoolTourAccessJdbcRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

/**
 * School-scoped tour ownership for {@code SCHOOL_REPRESENTATIVE} observers.
 * Resolves {@code school_id} from the school-rep profile and checks operation plans
 * via {@code bookings.school_id} (with school-rep profile fallback).
 */
@Service
public class SchoolTourAccessService {

    private final SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository;
    private final SchoolTourAccessJdbcRepository schoolTourAccessJdbcRepository;

    public SchoolTourAccessService(
            SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository,
            SchoolTourAccessJdbcRepository schoolTourAccessJdbcRepository) {
        this.schoolRepresentativeProfileRepository = schoolRepresentativeProfileRepository;
        this.schoolTourAccessJdbcRepository = schoolTourAccessJdbcRepository;
    }

    @Transactional(readOnly = true)
    public boolean isSchoolRepresentative(UUID accountId) {
        return resolveSchoolId(accountId).isPresent();
    }

    @Transactional(readOnly = true)
    public Optional<UUID> resolveSchoolId(UUID accountId) {
        if (accountId == null) {
            return Optional.empty();
        }
        return schoolRepresentativeProfileRepository.findByAccount_Id(accountId)
                .map(profile -> profile.getSchool() != null ? profile.getSchool().getId() : null)
                .filter(id -> id != null);
    }

    @Transactional(readOnly = true)
    public boolean planBelongsToSchool(UUID operationPlanId, UUID schoolId) {
        if (operationPlanId == null || schoolId == null) {
            return false;
        }
        return schoolTourAccessJdbcRepository.findPlanSchoolIds(operationPlanId).stream()
                .anyMatch(schoolId::equals);
    }

    @Transactional(readOnly = true)
    public boolean bookingBelongsToSchool(UUID bookingId, UUID schoolId) {
        if (bookingId == null || schoolId == null) {
            return false;
        }
        return schoolTourAccessJdbcRepository.findBookingSchoolIds(bookingId).stream()
                .anyMatch(schoolId::equals);
    }

    @Transactional(readOnly = true)
    public boolean canAccessTourAsSchoolRep(UUID accountId, UUID operationPlanId) {
        return resolveSchoolId(accountId)
                .map(schoolId -> planBelongsToSchool(operationPlanId, schoolId))
                .orElse(false);
    }

    @Transactional(readOnly = true)
    public boolean canAccessBookingAsSchoolRep(UUID accountId, UUID bookingId) {
        return resolveSchoolId(accountId)
                .map(schoolId -> bookingBelongsToSchool(bookingId, schoolId))
                .orElse(false);
    }

    /**
     * School-owned tour check for incident keys (operation plan and/or booking).
     */
    @Transactional(readOnly = true)
    public boolean canAccessIncidentTourAsSchoolRep(UUID accountId, UUID operationPlanId, UUID bookingId) {
        Optional<UUID> schoolId = resolveSchoolId(accountId);
        if (schoolId.isEmpty()) {
            return false;
        }
        if (operationPlanId != null && planBelongsToSchool(operationPlanId, schoolId.get())) {
            return true;
        }
        return bookingId != null && bookingBelongsToSchool(bookingId, schoolId.get());
    }

    /**
     * If the account is a school representative, require the tour to belong to their school.
     * Non-school-rep accounts are left unchanged (other policies apply).
     */
    @Transactional(readOnly = true)
    public void assertTourAccessibleIfSchoolRep(UUID accountId, UUID operationPlanId) {
        Optional<UUID> schoolId = resolveSchoolId(accountId);
        if (schoolId.isEmpty()) {
            return;
        }
        if (!planBelongsToSchool(operationPlanId, schoolId.get())) {
            throw new AppException(
                    "SCHOOL_TOUR_FORBIDDEN",
                    "You are not allowed to access tours for another school",
                    HttpStatus.FORBIDDEN);
        }
    }
}
