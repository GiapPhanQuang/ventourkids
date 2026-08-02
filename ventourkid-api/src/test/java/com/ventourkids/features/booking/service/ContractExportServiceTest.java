package com.ventourkids.features.booking.service;

import com.ventourkids.features.booking.entity.Contract;
import com.ventourkids.features.booking.entity.ContractClauseSnapshot;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link ContractExportService} — mã TC: CEXP (xem KTBMS-BOOKING-TDD-001 §7.2).
 */
class ContractExportServiceTest {

    private ContractExportService service;

    @BeforeEach
    void setUp() {
        service = new ContractExportService();
    }

    private String bodyWithoutBom(byte[] out) {
        return new String(out, 3, out.length - 3, StandardCharsets.UTF_8);
    }

    @Test
        // CEXP-TC-001 — renderDoc bắt đầu bằng BOM UTF-8 + có quốc hiệu/biến đã resolve
    void renderDocStartsWithBomAndResolvesVariables() {
        Contract contract = mock(Contract.class);
        when(contract.getVariables()).thenReturn(Map.of("ten_truong", "Tiểu học A"));
        when(contract.getClauses()).thenReturn(List.of(
                new ContractClauseSnapshot(1, "Phạm vi", "Trường {{ten_truong}} tổ chức", true, true)));

        byte[] out = service.renderDoc(contract);

        assertEquals((byte) 0xEF, out[0]);
        assertEquals((byte) 0xBB, out[1]);
        assertEquals((byte) 0xBF, out[2]);

        String html = bodyWithoutBom(out);
        assertTrue(html.contains("CỘNG HÒA XÃ HỘI CHỦ NGHĨA VIỆT NAM"), "phải có quốc hiệu");
        assertTrue(html.contains("Tiểu học A"), "biến ten_truong phải được resolve trong body");
        assertTrue(html.contains("ĐIỀU 1. Phạm vi"), "heading điều khoản phải xuất hiện");
    }

    @Test
        // CEXP-TC-002 (biên) — không có clause nhưng có content legacy → in nguyên văn, không lỗi
    void renderDocFallsBackToLegacyContent() {
        Contract contract = mock(Contract.class);
        when(contract.getVariables()).thenReturn(Map.of());
        when(contract.getClauses()).thenReturn(List.of());
        when(contract.getContent()).thenReturn("Hợp đồng tự soạn nội dung X");

        byte[] out = service.renderDoc(contract);

        String html = bodyWithoutBom(out);
        assertTrue(html.contains("Hợp đồng tự soạn nội dung X"));
    }
}
