package com.ventourkids.features.roster.service;

import com.ventourkids.features.roster.entity.SchoolClass;
import com.ventourkids.features.roster.repository.SchoolClassRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SchoolClassServiceTest {
    private final SchoolClassRepository repository = mock(SchoolClassRepository.class);
    private final SchoolClassService service = new SchoolClassService(new ClassNameNormalizer(), repository);

    @Test
    void createsMissingClass() {
        when(repository.findBySchoolIdAndAcademicYearAndNormalizedClassName(any(), any(), any())).thenReturn(Optional.empty());
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        SchoolClassService.SchoolClassResult result = service.findOrCreateClass(UUID.randomUUID(), "2026-2027", "6A2");

        assertThat(result.createdClass()).isTrue();
        assertThat(result.schoolClass().getNormalizedClassName()).isEqualTo("6a2");
    }

    @Test
    void reusesExistingClass() {
        UUID schoolId = UUID.randomUUID();
        SchoolClass existing = new SchoolClass(schoolId, "2026-2027", "6A1", "6a1");
        when(repository.findBySchoolIdAndAcademicYearAndNormalizedClassName(schoolId, "2026-2027", "6a1"))
                .thenReturn(Optional.of(existing));

        SchoolClassService.SchoolClassResult result = service.findOrCreateClass(schoolId, "2026-2027", "6a1");

        assertThat(result.createdClass()).isFalse();
        assertThat(result.schoolClass()).isSameAs(existing);
    }
}
