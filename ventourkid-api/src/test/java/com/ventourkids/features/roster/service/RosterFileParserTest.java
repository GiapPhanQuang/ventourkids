package com.ventourkids.features.roster.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.roster.dto.RosterImportScope;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RosterFileParserTest {
    private final RosterFileParser parser = new RosterFileParser(
            new RosterTemplateValidator(), new AccompanyingTemplateValidator());

    @Test
    void parsesCsvRosterRows() {
        MockMultipartFile file = csv("""
                fullName,parentPhone,dateOfBirth,className,identityNumber,studentCode,gender,parentEmail
                Student One,0901234567,2015-01-01,6A1,ID001,S001,Nam,parent@example.com
                """);

        assertThat(parser.parse(file)).hasSize(1);
    }

    @Test
    void rejectsFormulaInjectionValues() {
        MockMultipartFile file = csv("""
                fullName,parentPhone,dateOfBirth,className,identityNumber,studentCode,gender,parentEmail
                =cmd,0901234567,2015-01-01,6A1,ID001,S001,Nam,parent@example.com
                """);

        assertThatThrownBy(() -> parser.parse(file)).isInstanceOf(AppException.class);
    }

    @Test
    void parsesUnifiedTemplate_withSoXeAndLoaiXe() {
        MockMultipartFile file = csv("""
                Họ và tên HS,Ngày sinh,Lớp,SĐT phụ huynh,Email liên hệ,Mã định danh,Số xe,Loại Xe
                Student One,14/3/2019,6A1,0901234567,parent@example.com,201900000001,Xe Số 01,Xe 45 chỗ
                """);

        var rows = parser.parse(file);
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).dateOfBirth()).isEqualTo(java.time.LocalDate.of(2019, 3, 14));
        assertThat(rows.get(0).identityNumber()).isEqualTo("201900000001");
        assertThat(rows.get(0).parentEmail()).isEqualTo("parent@example.com");
        assertThat(rows.get(0).vehicleLabel()).isEqualTo("Xe Số 01");
        assertThat(rows.get(0).vehicleType()).isEqualTo("Xe 45 chỗ");
    }

    @Test
    void rejectsStudentCsvMissingIdentityNumberColumn() {
        MockMultipartFile file = csv("""
                fullName,parentPhone,dateOfBirth,className,parentEmail
                Student One,0901234567,2015-01-01,6A1,parent@example.com
                """);

        assertThatThrownBy(() -> parser.parse(file))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("thiếu các cột bắt buộc")
                .hasMessageContaining("identityNumber");
    }

    @Test
    void parsesUnifiedImportXlsx() throws Exception {
        Path path = Path.of("../../06-Testing/mock-data/roster_demo_defense_20_students_2_buses.xlsx")
                .normalize().toAbsolutePath();
        MockMultipartFile file = new MockMultipartFile("file", "roster_demo_defense_20_students_2_buses.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", Files.readAllBytes(path));

        var workbook = parser.parseWorkbookContent(file, RosterImportScope.STUDENTS);

        assertThat(workbook.students()).hasSize(20);
        assertThat(workbook.accompanying()).hasSize(4);
        assertThat(workbook.accompanying().stream()
                .filter(row -> row.participantRole() == com.ventourkids.features.roster.entity.AccompanyingParticipantRole.HOMEROOM_TEACHER))
                .hasSize(2);
        assertThat(workbook.classVehicleMappings()).isEmpty();
        assertThat(workbook.students().get(0).identityNumber()).isNotBlank();
        assertThat(workbook.students().get(0).parentEmail()).isEqualTo("parent.demo1@example.com");
        assertThat(workbook.students().get(0).vehicleLabel()).isEqualToIgnoringCase("Xe số 01");
        assertThat(workbook.students().get(0).vehicleType()).contains("16");
        assertThat(workbook.accompanying())
                .anySatisfy(row -> assertThat(row.email()).isNotBlank());
    }

    private MockMultipartFile csv(String content) {
        return new MockMultipartFile("file", "roster.csv", "text/csv", content.getBytes(StandardCharsets.UTF_8));
    }
}
