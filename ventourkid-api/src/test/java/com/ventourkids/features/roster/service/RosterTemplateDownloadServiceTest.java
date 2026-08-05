package com.ventourkids.features.roster.service;

import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit test cho {@link RosterTemplateDownloadService} — dựng file Excel mẫu import roster.
 * Mở lại bằng POI để kiểm cấu trúc (header + số dòng mẫu).
 */
class RosterTemplateDownloadServiceTest {

    private final RosterTemplateDownloadService service = new RosterTemplateDownloadService();

    @Test
    void buildStudentRosterTemplate_producesValidXlsxWithExpectedHeaders() throws Exception {
        byte[] bytes = service.buildStudentRosterTemplate();

        assertThat(bytes).isNotEmpty();
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            Sheet sheet = workbook.getSheet("Danh sách học sinh");
            assertThat(sheet).isNotNull();

            var header = sheet.getRow(0);
            assertThat(header.getCell(0).getStringCellValue()).isEqualTo("TT");
            assertThat(header.getCell(1).getStringCellValue()).isEqualTo("Họ và tên HS");
            assertThat(header.getCell(7).getStringCellValue()).isEqualTo("Email phụ huynh");
            assertThat(header.getCell(10).getStringCellValue()).isEqualTo("Loại Xe");

            // 1 header + 5 dòng mẫu (bao gồm PH/GVCN/GV để minh hoạ người đi kèm)
            assertThat(sheet.getLastRowNum()).isEqualTo(5);
            assertThat(sheet.getRow(1).getCell(1).getStringCellValue()).isEqualTo("Nguyễn Văn An");
        }
    }
}
