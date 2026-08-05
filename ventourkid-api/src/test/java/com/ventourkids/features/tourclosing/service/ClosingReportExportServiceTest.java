package com.ventourkids.features.tourclosing.service;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit test cho {@link ClosingReportExportService} — render báo cáo sau tour ra .doc (HTML-in-doc). Service thuần.
 */
class ClosingReportExportServiceTest {

    private final ClosingReportExportService service = new ClosingReportExportService();

    @Test
    void renderDoc_prependsUtf8Bom_andEmbedsTourInfo() {
        byte[] out = service.renderDoc(Map.of("tour", Map.of("schoolName", "Trường Tiểu học A")));

        assertThat(out.length).isGreaterThan(3);
        assertThat(out[0]).isEqualTo((byte) 0xEF);
        assertThat(out[1]).isEqualTo((byte) 0xBB);
        assertThat(out[2]).isEqualTo((byte) 0xBF);

        String html = new String(out, StandardCharsets.UTF_8);
        assertThat(html).contains("BÁO CÁO VẬN HÀNH SAU TOUR").contains("Trường Tiểu học A");
    }

    @Test
    void renderDoc_nullSnapshot_stillRendersTemplate() {
        String html = new String(service.renderDoc(null), StandardCharsets.UTF_8);
        assertThat(html).contains("BÁO CÁO VẬN HÀNH SAU TOUR");
    }

    @Test
    void renderHtml_containsExpectedSections() {
        String html = service.renderHtml(Map.of());
        assertThat(html).contains("Thông tin tour");
    }
}
