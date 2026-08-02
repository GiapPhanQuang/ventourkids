package com.ventourkids.features.roster.service;

import com.ventourkids.features.roster.dto.RosterImportScope;
import com.ventourkids.features.roster.entity.AccompanyingParticipantRole;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayOutputStream;

import static org.assertj.core.api.Assertions.assertThat;

class AccompanyingImportParseTest {
    private final RosterFileParser parser = new RosterFileParser(
            new RosterTemplateValidator(), new AccompanyingTemplateValidator());

    @Test
    void parsesMultiSheetWorkbookWithStudentsAndAccompanying() throws Exception {
        byte[] bytes;
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet students = workbook.createSheet("Students");
            Row studentHeader = students.createRow(0);
            String[] studentHeaders = {
                    "fullName", "className", "dateOfBirth", "parentPhone", "identityNumber", "studentCode", "gender"
            };
            for (int i = 0; i < studentHeaders.length; i++) {
                studentHeader.createCell(i).setCellValue(studentHeaders[i]);
            }
            Row studentRow = students.createRow(1);
            studentRow.createCell(0).setCellValue("Nguyen Van A");
            studentRow.createCell(1).setCellValue("6A1");
            studentRow.createCell(2).setCellValue("2015-01-01");
            studentRow.createCell(3).setCellValue("0901234567");
            studentRow.createCell(4).setCellValue("");
            studentRow.createCell(5).setCellValue("S001");
            studentRow.createCell(6).setCellValue("Nam");

            Sheet adults = workbook.createSheet("Accompanying");
            Row adultHeader = adults.createRow(0);
            String[] adultHeaders = {"fullName", "participantRole", "phone", "assignedClassName"};
            for (int i = 0; i < adultHeaders.length; i++) {
                adultHeader.createCell(i).setCellValue(adultHeaders[i]);
            }
            Row adultRow = adults.createRow(1);
            adultRow.createCell(0).setCellValue("Tran Thi B");
            adultRow.createCell(1).setCellValue("TEACHER");
            adultRow.createCell(2).setCellValue("0912345678");
            adultRow.createCell(3).setCellValue("6A1");

            workbook.write(out);
            bytes = out.toByteArray();
        }

        MockMultipartFile file = new MockMultipartFile(
                "file", "roster.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                bytes);

        // 1 luồng import duy nhất (2026-07-24) — importScope không còn lọc kết quả nữa, cả 2 sheet
        // luôn được trích ra cùng lúc bất kể giá trị scope truyền vào.
        var parsed = parser.parseWorkbookContent(file, RosterImportScope.STUDENTS);
        assertThat(parsed.students()).hasSize(1);
        assertThat(parsed.accompanying()).hasSize(1);
        assertThat(parsed.accompanying().get(0).participantRole()).isEqualTo(AccompanyingParticipantRole.TEACHER);
        assertThat(parsed.accompanying().get(0).phone()).isEqualTo("0912345678");

        var parsedAgain = parser.parseWorkbookContent(file, RosterImportScope.ACCOMPANYING);
        assertThat(parsedAgain.students()).hasSize(1);
        assertThat(parsedAgain.accompanying()).hasSize(1);
    }

    @Test
    void parsesVietnameseRoleAliases() {
        AccompanyingTemplateValidator validator = new AccompanyingTemplateValidator();
        assertThat(validator.parseRole("GV")).isEqualTo(AccompanyingParticipantRole.TEACHER);
        assertThat(validator.parseRole("GVCN")).isEqualTo(AccompanyingParticipantRole.HOMEROOM_TEACHER);
        assertThat(validator.parseRole("PH đi cùng")).isEqualTo(AccompanyingParticipantRole.ACCOMPANYING_PARENT);
        assertThat(validator.parseRole("HDV")).isEqualTo(AccompanyingParticipantRole.TOUR_GUIDE);
        assertThat(validator.parseRole("Y tế")).isEqualTo(AccompanyingParticipantRole.MEDICAL_STAFF);
    }
}
