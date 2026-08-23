package com.ventourkids.features.tourclosing.service;

import com.ventourkids.features.tourclosing.entity.SettlementMoneySnapshot;
import com.ventourkids.features.tourclosing.entity.TourSettlementOutcome;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class SettlementAppendixExportServiceTest {

    private final SettlementAppendixExportService service = new SettlementAppendixExportService();

    @Test
    void renderHtml_isLegalAppendixWithPartiesAndBilledTotals() {
        SettlementMoneySnapshot contracted = SettlementMoneySnapshot.of(
                40, 2, 0, new BigDecimal("1000000"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("12000000"));
        SettlementMoneySnapshot actual = SettlementMoneySnapshot.of(
                38, 2, 0, new BigDecimal("1000000"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("12000000"));
        String html = service.renderHtml(
                UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"),
                UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb"),
                Map.of("ten_truong", "THCS Hoa Sen", "ten_cong_ty", "CÔNG TY VENTOURKIDS"),
                contracted,
                actual,
                actual,
                TourSettlementOutcome.APPENDIX_DECREASE,
                "Hai hoc sinh om khong di",
                Instant.parse("2026-08-23T06:00:00Z"),
                false);

        assertThat(html).contains("CỘNG HÒA XÃ HỘI CHỦ NGHĨA VIỆT NAM");
        assertThat(html).contains("PHỤ LỤC HỢP ĐỒNG ĐIỀU CHỈNH GIẢM GIÁ TRỊ");
        assertThat(html).contains("THCS Hoa Sen");
        assertThat(html).contains("CÔNG TY VENTOURKIDS");
        assertThat(html).contains("ĐẠI DIỆN BÊN A");
        assertThat(html).contains("Hai hoc sinh om khong di");
        assertThat(html).doesNotContain("DỰ THẢO");
        assertThat(html).contains("38");
    }

    @Test
    void renderHtml_doesNotOverwriteFrozenContractTotal() {
        SettlementMoneySnapshot contracted = SettlementMoneySnapshot.of(
                40, 2, 0, new BigDecimal("1000000"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("12000000"));
        contracted.setTotal(new BigDecimal("41000000.00"));
        service.renderHtml(
                UUID.randomUUID(),
                UUID.randomUUID(),
                Map.of(),
                contracted,
                contracted,
                contracted,
                TourSettlementOutcome.NO_ADJUSTMENT,
                null,
                Instant.parse("2026-08-23T06:00:00Z"),
                true);
        assertThat(contracted.getTotal()).isEqualByComparingTo(new BigDecimal("41000000.00"));
    }
}
