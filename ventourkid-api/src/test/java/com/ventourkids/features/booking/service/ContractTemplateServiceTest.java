package com.ventourkids.features.booking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.booking.entity.ContractClauseSnapshot;
import com.ventourkids.features.booking.entity.ContractTemplate;
import com.ventourkids.features.booking.entity.ContractTemplateClause;
import com.ventourkids.features.booking.entity.ContractTemplateStatus;
import com.ventourkids.features.booking.repository.ContractTemplateRepository;
import com.ventourkids.features.identity.repository.SchoolRepresentativeProfileRepository;
import com.ventourkids.management.activity.repository.ActivityRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link ContractTemplateService} — mã TC: CTPL (xem KTBMS-BOOKING-TDD-001 §7.1).
 */
class ContractTemplateServiceTest {

    private static final String BLANK = "................";

    private ContractTemplateRepository templateRepository;
    private ContractTemplateService service;

    @BeforeEach
    void setUp() {
        templateRepository = mock(ContractTemplateRepository.class);
        service = new ContractTemplateService(
                templateRepository,
                mock(SchoolRepresentativeProfileRepository.class),
                mock(ActivityRepository.class),
                "Rep", "Director", "0900", "MST", "Addr");
    }

    // CTPL-TC-006 — resolvePlaceholders (static)
    @Test
    void resolvePlaceholdersNullTextReturnsEmpty() {
        assertEquals("", ContractTemplateService.resolvePlaceholders(null, Map.of()));
    }

    @Test
    void resolvePlaceholdersReplacesKnownVariable() {
        String out = ContractTemplateService.resolvePlaceholders(
                "Trường {{ten_truong}} xác nhận", Map.of("ten_truong", "Tiểu học A"));
        assertEquals("Trường Tiểu học A xác nhận", out);
    }

    @Test
    void resolvePlaceholdersUsesBlankWhenMissingOrEmpty() {
        assertEquals("Đơn giá " + BLANK,
                ContractTemplateService.resolvePlaceholders("Đơn giá {{don_gia}}", Map.of()));
        assertEquals("Đơn giá " + BLANK,
                ContractTemplateService.resolvePlaceholders("Đơn giá {{don_gia}}", Map.of("don_gia", "  ")));
    }

    // CTPL-TC-001/002 — getActiveTemplateOrThrow
    @Test
    void getActiveTemplateThrowsWhenNoneActive() {
        when(templateRepository.findFirstByStatusOrderByVersionDescCreatedAtDesc(ContractTemplateStatus.ACTIVE))
                .thenReturn(Optional.empty());

        AppException ex = assertThrows(AppException.class, () -> service.getActiveTemplateOrThrow());
        assertEquals("BKG_TEMPLATE_NOT_ACTIVE", ex.getCode());
    }

    @Test
    void getActiveTemplateReturnsWhenPresent() {
        ContractTemplate template = mock(ContractTemplate.class);
        when(templateRepository.findFirstByStatusOrderByVersionDescCreatedAtDesc(ContractTemplateStatus.ACTIVE))
                .thenReturn(Optional.of(template));

        assertEquals(template, service.getActiveTemplateOrThrow());
    }

    // getClauses not found
    @Test
    void getClausesThrowsWhenTemplateMissing() {
        UUID id = UUID.randomUUID();
        when(templateRepository.findById(id)).thenReturn(Optional.empty());

        AppException ex = assertThrows(AppException.class, () -> service.getClauses(id));
        assertEquals("BKG_TEMPLATE_NOT_FOUND", ex.getCode());
    }

    // CTPL-TC-004 — assertPlaceholdersKnown unknown placeholder
    @Test
    void assertPlaceholdersKnownRejectsUnknown() {
        ContractTemplateClause clause = mock(ContractTemplateClause.class);
        when(clause.getBody()).thenReturn("Nội dung {{khong_ton_tai}}");
        when(clause.getHeading()).thenReturn("Điều 1");

        AppException ex = assertThrows(AppException.class,
                () -> service.assertPlaceholdersKnown(List.of(clause)));
        assertEquals("BKG_PLACEHOLDER_UNKNOWN", ex.getCode());
    }

    // CTPL-TC-005 — assertPlaceholdersKnown all known → ok
    @Test
    void assertPlaceholdersKnownAcceptsCatalogPlaceholders() {
        ContractTemplateClause clause = mock(ContractTemplateClause.class);
        when(clause.getBody()).thenReturn("Trường {{ten_truong}}, số HS {{so_hoc_sinh}}");

        assertDoesNotThrow(() -> service.assertPlaceholdersKnown(List.of(clause)));
    }

    // CTPL-TC-007 — snapshotClauses sorts by sortOrder
    @Test
    void snapshotClausesSortsBySortOrder() {
        ContractTemplate template = mock(ContractTemplate.class);
        ContractTemplateClause c2 = clause(2, "Hai", "b2");
        ContractTemplateClause c1 = clause(1, "Một", "b1");
        when(template.getClauses()).thenReturn(List.of(c2, c1));

        List<ContractClauseSnapshot> snapshots = service.snapshotClauses(template);

        assertEquals(2, snapshots.size());
        assertEquals("Một", snapshots.get(0).getHeading());
        assertEquals("Hai", snapshots.get(1).getHeading());
    }

    private static ContractTemplateClause clause(int order, String heading, String body) {
        ContractTemplateClause c = mock(ContractTemplateClause.class);
        when(c.getSortOrder()).thenReturn(order);
        when(c.getHeading()).thenReturn(heading);
        when(c.getBody()).thenReturn(body);
        when(c.isEditable()).thenReturn(true);
        when(c.isRequired()).thenReturn(true);
        return c;
    }
}
