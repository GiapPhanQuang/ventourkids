package com.ventourkids.features.schoolregistration.service;

import com.ventourkids.features.identity.entity.School;
import com.ventourkids.features.identity.entity.SchoolStatus;
import com.ventourkids.features.identity.repository.SchoolRepository;
import com.ventourkids.features.schoolregistration.dto.PublicSchoolSearchResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/**
 * Unit test cho {@link PublicSchoolSearchService} — tìm trường ACTIVE (có/không keyword) + map response.
 */
@ExtendWith(MockitoExtension.class)
class PublicSchoolSearchServiceTest {

    @Mock
    private SchoolRepository schoolRepository;

    private PublicSchoolSearchService service;

    @BeforeEach
    void setUp() {
        service = new PublicSchoolSearchService(schoolRepository);
    }

    private School school(String name) {
        School s = mock(School.class);
        when(s.getId()).thenReturn(UUID.randomUUID());
        when(s.getName()).thenReturn(name);
        return s;
    }

    @Test
    void search_noKeyword_listsActiveSchools() {
        Pageable pageable = PageRequest.of(0, 10);
        Page<School> page = new PageImpl<>(List.of(school("Trường A")));
        when(schoolRepository.findByStatus(SchoolStatus.ACTIVE, pageable)).thenReturn(page);

        Page<PublicSchoolSearchResponse> result = service.search("  ", pageable);

        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getContent().get(0).name()).isEqualTo("Trường A");
    }

    @Test
    void search_withKeyword_usesNameContainingQuery() {
        Pageable pageable = PageRequest.of(0, 10);
        Page<School> page = new PageImpl<>(List.of(school("Tiểu học B")));
        when(schoolRepository.findByStatusAndNameContainingIgnoreCase(
                eq(SchoolStatus.ACTIVE), eq("tiểu học"), any(Pageable.class))).thenReturn(page);

        Page<PublicSchoolSearchResponse> result = service.search("  tiểu học  ", pageable);

        assertThat(result.getContent().get(0).name()).isEqualTo("Tiểu học B");
        verify(schoolRepository).findByStatusAndNameContainingIgnoreCase(
                SchoolStatus.ACTIVE, "tiểu học", pageable);
        verifyNoMoreInteractions(schoolRepository);
    }
}
