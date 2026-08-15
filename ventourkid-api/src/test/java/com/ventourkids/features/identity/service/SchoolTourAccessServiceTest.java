package com.ventourkids.features.identity.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.entity.School;
import com.ventourkids.features.identity.entity.SchoolRepresentativeProfile;
import com.ventourkids.features.identity.repository.SchoolRepresentativeProfileRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SchoolTourAccessServiceTest {

    @Mock
    private SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository;

    @Mock
    private JdbcTemplate jdbcTemplate;

    private SchoolTourAccessService service;

    @BeforeEach
    void setUp() {
        service = new SchoolTourAccessService(schoolRepresentativeProfileRepository, jdbcTemplate);
    }

    @Test
    void resolveSchoolIdReturnsEmptyWhenNotSchoolRep() {
        UUID accountId = UUID.randomUUID();
        when(schoolRepresentativeProfileRepository.findByAccount_Id(accountId)).thenReturn(Optional.empty());

        assertThat(service.resolveSchoolId(accountId)).isEmpty();
        assertThat(service.isSchoolRepresentative(accountId)).isFalse();
    }

    @Test
    void canAccessTourAsSchoolRepWhenSchoolMatches() {
        UUID accountId = UUID.randomUUID();
        UUID schoolId = UUID.randomUUID();
        UUID tourId = UUID.randomUUID();
        SchoolRepresentativeProfile profile = profileFor(schoolId);
        when(schoolRepresentativeProfileRepository.findByAccount_Id(accountId)).thenReturn(Optional.of(profile));
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), eq(tourId)))
                .thenReturn(List.of(schoolId));

        assertThat(service.canAccessTourAsSchoolRep(accountId, tourId)).isTrue();
        assertThatCode(() -> service.assertTourAccessibleIfSchoolRep(accountId, tourId))
                .doesNotThrowAnyException();
    }

    @Test
    void assertTourAccessibleIfSchoolRepRejectsOtherSchool() {
        UUID accountId = UUID.randomUUID();
        UUID schoolId = UUID.randomUUID();
        UUID otherSchoolId = UUID.randomUUID();
        UUID tourId = UUID.randomUUID();
        when(schoolRepresentativeProfileRepository.findByAccount_Id(accountId))
                .thenReturn(Optional.of(profileFor(schoolId)));
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), eq(tourId)))
                .thenReturn(List.of(otherSchoolId));

        assertThatThrownBy(() -> service.assertTourAccessibleIfSchoolRep(accountId, tourId))
                .isInstanceOf(AppException.class)
                .satisfies(error -> assertThat(((AppException) error).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
    }

    @Test
    void assertTourAccessibleIfSchoolRepNoOpsForNonSchoolActors() {
        UUID accountId = UUID.randomUUID();
        UUID tourId = UUID.randomUUID();
        when(schoolRepresentativeProfileRepository.findByAccount_Id(accountId)).thenReturn(Optional.empty());

        assertThatCode(() -> service.assertTourAccessibleIfSchoolRep(accountId, tourId))
                .doesNotThrowAnyException();
    }

    private static SchoolRepresentativeProfile profileFor(UUID schoolId) {
        School school = new School();
        school.setId(schoolId);
        SchoolRepresentativeProfile profile = new SchoolRepresentativeProfile();
        profile.setSchool(school);
        return profile;
    }
}
