package com.ventourkids.features.schoolregistration.service;

import com.ventourkids.features.identity.entity.School;
import com.ventourkids.features.identity.entity.SchoolStatus;
import com.ventourkids.features.identity.repository.SchoolRepository;
import com.ventourkids.features.schoolregistration.dto.PublicSchoolSearchResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class PublicSchoolSearchService {
    private final SchoolRepository schoolRepository;

    public PublicSchoolSearchService(SchoolRepository schoolRepository) {
        this.schoolRepository = schoolRepository;
    }

    @Transactional(readOnly = true)
    public Page<PublicSchoolSearchResponse> search(String keyword, Pageable pageable) {
        Page<School> schools = StringUtils.hasText(keyword)
                ? schoolRepository.findByStatusAndNameContainingIgnoreCase(SchoolStatus.ACTIVE, keyword.trim(), pageable)
                : schoolRepository.findByStatus(SchoolStatus.ACTIVE, pageable);
        return schools.map(this::toResponse);
    }

    private PublicSchoolSearchResponse toResponse(School school) {
        return new PublicSchoolSearchResponse(
                school.getId(),
                school.getName(),
                school.getAddressLine(),
                school.getPhone(),
                school.getEmail(),
                school.getWebsiteUrl(),
                school.getLatitude(),
                school.getLongitude());
    }
}
