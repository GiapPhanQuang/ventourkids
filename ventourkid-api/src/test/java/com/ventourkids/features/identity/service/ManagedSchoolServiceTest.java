package com.ventourkids.features.identity.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.entity.School;
import com.ventourkids.features.identity.entity.SchoolStatus;
import com.ventourkids.features.identity.repository.SchoolRepository;
import com.ventourkids.features.identity.repository.SchoolRepresentativeProfileRepository;
import com.ventourkids.features.identity.service.ManagedSchoolService.CreateManagedSchoolRequest;
import com.ventourkids.features.identity.service.SchoolDedupeService.SchoolCandidate;
import com.ventourkids.features.identity.service.SchoolDedupeService.SchoolDuplicateMatch;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link ManagedSchoolService} — mã TC: MSCH (xem KTBMS-IAM-TDD-003 §bổ sung).
 */
class ManagedSchoolServiceTest {

    private SchoolRepository schoolRepository;
    private SchoolRepresentativeProfileRepository profileRepository;
    private SchoolDedupeService schoolDedupeService;
    private ManagedSchoolService service;

    @BeforeEach
    void setUp() {
        schoolRepository = mock(SchoolRepository.class);
        profileRepository = mock(SchoolRepresentativeProfileRepository.class);
        schoolDedupeService = mock(SchoolDedupeService.class);
        service = new ManagedSchoolService(schoolRepository, profileRepository, schoolDedupeService);
    }

    private CreateManagedSchoolRequest validRequest() {
        return new CreateManagedSchoolRequest(
                "Trường Tiểu học A", "123 Đường X", "+84900000010", "school@a.test",
                21.0, 105.0, "Cô B", "Hiệu trưởng", "+84900000011", "b@a.test");
    }

    @Test
        // MSCH-TC-002 — thiếu tên trường → IAM_VALIDATION
    void createRejectsBlankName() {
        CreateManagedSchoolRequest req = new CreateManagedSchoolRequest(
                "  ", "addr", "+84900000010", null, null, null, "Cô B", null, "+84900000011", null);

        AppException ex = assertThrows(AppException.class,
                () -> service.create(req, UUID.randomUUID()));

        assertEquals("IAM_VALIDATION", ex.getCode());
    }

    @Test
        // MSCH-TC-004 — hard duplicate → IAM_SCHOOL_DUPLICATE (chốt chống trùng)
    void createRejectsHardDuplicate() {
        SchoolDuplicateMatch hard = new SchoolDuplicateMatch(
                UUID.randomUUID(), "Trường Tiểu học A", "123 Đường X", "+84900000010",
                null, null, null, SchoolDedupeService.STRENGTH_HARD, "Trùng tên trường");
        when(schoolDedupeService.findMatches(any())).thenReturn(List.of(hard));

        AppException ex = assertThrows(AppException.class,
                () -> service.create(validRequest(), UUID.randomUUID()));

        assertEquals("IAM_SCHOOL_DUPLICATE", ex.getCode());
    }

    @Test
        // MSCH-TC-001 — không trùng → tạo school PENDING_VERIFICATION + profile managed (account null)
    void createSucceedsWhenNoDuplicate() {
        when(schoolDedupeService.findMatches(any())).thenReturn(List.of());
        when(schoolRepository.save(any(School.class))).thenAnswer(inv -> inv.getArgument(0));
        when(profileRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        var response = service.create(validRequest(), UUID.randomUUID());

        assertEquals("Trường Tiểu học A", response.schoolName());
        assertEquals(SchoolStatus.PENDING_VERIFICATION.name(), response.schoolStatus());
        assertFalse(response.hasAccount());
        verify(schoolRepository).save(any(School.class));
        verify(profileRepository).save(any());
    }

    @Test
        // MSCH-TC-004b — checkDuplicates uỷ quyền cho SchoolDedupeService
    void checkDuplicatesDelegates() {
        SchoolCandidate candidate = new SchoolCandidate("A", "addr", "+84900000010", null, null);
        SchoolDuplicateMatch match = new SchoolDuplicateMatch(
                UUID.randomUUID(), "A", "addr", "+84900000010", null, null, null, "SOFT", "gần giống");
        when(schoolDedupeService.findMatches(candidate)).thenReturn(List.of(match));

        List<SchoolDuplicateMatch> result = service.checkDuplicates(candidate);

        assertEquals(1, result.size());
        assertEquals("A", result.get(0).name());
    }

    @Test
        // MSCH-TC-006b (biên) — search query rỗng → list rỗng, không gọi repo
    void searchEmptyQueryReturnsEmpty() {
        assertTrue(service.search("   ").isEmpty());
    }
}
