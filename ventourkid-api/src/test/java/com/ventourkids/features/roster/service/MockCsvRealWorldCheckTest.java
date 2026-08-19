package com.ventourkids.features.roster.service;

import com.ventourkids.features.roster.dto.AccompanyingRow;
import com.ventourkids.features.roster.dto.ParsedRosterWorkbook;
import com.ventourkids.features.roster.dto.RosterImportScope;
import com.ventourkids.features.roster.entity.AccompanyingParticipantRole;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Regression cho mock danh sách trường: header có mã định danh (không cột Xe), ngày {@code d/M/yyyy},
 * và file gộp HS + PH/GVCN.
 */
class MockCsvRealWorldCheckTest {
    private final RosterFileParser parser = new RosterFileParser(
            new RosterTemplateValidator(), new AccompanyingTemplateValidator());

    @Test
    void realWorldHeader_parsesWithIdentityAndVehicleColumns() {
        MockMultipartFile file = csv("""
                TT,Họ và tên HS,Ngày sinh,Lớp,Mã định danh,Tên phụ huynh,SĐT phụ huynh,Email liên hệ,Lưu ý đặc biệt,Số xe,Loại Xe
                1,Đinh Gia Bảo,14/03/2019,1B,201900000001,Đinh Văn Long,0900000101,parent@example.com,,Xe Số 01,Xe 45 chỗ
                2,Nguyễn Bảo Ngọc,22/06/2019,1B,201900000002,Nguyễn Thị Hoa,0900000102,parent@example.com,Dị ứng đậu phộng,Xe Số 01,Xe 45 chỗ
                3,Trần Gia Hân,08/09/2019,1B,201900000003,Trần Văn Nam,0900000103,parent@example.com,,Xe Số 01,Xe 45 chỗ
                """);

        ParsedRosterWorkbook workbook = parser.parseWorkbookContent(file, RosterImportScope.STUDENTS);
        assertThat(workbook.students()).hasSize(3);
        assertThat(workbook.students().get(0).fullName()).isEqualTo("Đinh Gia Bảo");
        assertThat(workbook.students().get(0).dateOfBirth()).isEqualTo(LocalDate.of(2019, 3, 14));
        assertThat(workbook.students().get(0).identityNumber()).isEqualTo("201900000001");
        assertThat(workbook.students().get(0).vehicleLabel()).isEqualTo("Xe Số 01");
        assertThat(workbook.students().get(0).vehicleType()).isEqualTo("Xe 45 chỗ");
        assertThat(workbook.students().get(1).notes()).contains("Dị ứng");
    }

    @Test
    void realWorldDateFormat_dMyyyy_parsesCorrectly() {
        MockMultipartFile file = csv("""
                Họ tên,Ngày sinh,Lớp,SĐT phụ huynh,Email liên hệ,Mã định danh,Mã HS,Giới tính,Tên phụ huynh
                Vương Gia Hưng,22/8/2019,1E,0900000215,parent@example.com,,,,Vương Văn Đức
                """);

        var rows = parser.parse(file);
        assertThat(rows.get(0).dateOfBirth()).isEqualTo(LocalDate.of(2019, 8, 22));
        assertThat(new RosterRowValidator().validate(rows.get(0))).isEmpty();
    }

    @Test
    void realWorldCombinedFile_studentsAndAccompanyingExtractedInOneParse() {
        // Toàn bộ 52 dòng dữ liệu thật của roster_by_vehicle_mock.csv (38 học sinh + 14 người lớn
        // PH/GVCN đánh dấu ở cột Ngày sinh, đúng thứ tự/tên/SĐT/lớp gốc) — header đã đủ 7 cột bắt
        // buộc và ngày ở dạng yyyy-MM-dd, GIỐNG CÁCH TEST THỨ 2 cô lập vấn đề, để cô lập riêng đúng
        // vấn đề thứ 3: "1 bảng gộp chung học sinh + người lớn đi kèm" (2026-07-24, sau khi gộp lại
        // thành 1 luồng import duy nhất theo yêu cầu người dùng — không cần tách file làm 2 nữa,
        // như hướng giải quyết tạm trước đó ở roster_accompanying_mock.csv).
        MockMultipartFile file = csv("""
                Họ tên,Ngày sinh,Lớp,SĐT phụ huynh,Email liên hệ,Mã định danh,Mã HS,Giới tính,Tên phụ huynh,Ghi chú
                Đinh Gia Bảo,2019-03-14,1B,0900000101,parent@example.com,,,,Đinh Văn Long,
                Nguyễn Bảo Ngọc,2019-06-22,1B,0900000102,parent@example.com,,,,Nguyễn Thị Hoa,
                Trần Gia Hân,2019-09-08,1B,0900000103,parent@example.com,,,,Trần Văn Nam,
                Lê Đức Anh,2019-11-30,1B,0900000104,parent@example.com,,,,Lê Thị Lan,
                Phạm Thảo Vy,2019-02-17,1B,0900000105,parent@example.com,,,,Phạm Văn Sơn,
                Hoàng Nhật Minh,2019-04-25,1C,0900000106,parent@example.com,,,,Hoàng Thị Mai,
                Vũ Khánh Linh,2019-07-12,1C,0900000107,parent@example.com,,,,Vũ Văn Hùng,
                Đặng Anh Tuấn,2019-10-19,1C,0900000108,parent@example.com,,,,Đặng Thị Huyền,
                Bùi Thu Trang,2019-12-05,1C,0900000109,parent@example.com,,,,Bùi Văn Phúc,
                Ngô Hoàng Long,2019-01-28,1C,0900000110,parent@example.com,,,,Ngô Thị Nga,
                Đỗ Thị Hạnh,PH,1B,0911000101,ph@example.com,,,,,
                Lý Văn Đức,PH,1C,0911000102,ph@example.com,,,,,
                Trịnh Thị Kim,GVCN,1B+1C,0911000103,gv@example.com,,,,,
                Phan Gia Bảo,2019-05-31,1D,0900000201,parent@example.com,,,,Phan Văn Khoa,
                Dương Thị Yến,2019-08-06,1D,0900000202,parent@example.com,,,,Dương Văn Tâm,
                Tô Gia Huy,2019-07-26,1D,0900000203,parent@example.com,,,,Tô Thị Hằng,
                Chu Bảo Trâm,2019-07-26,1D,0900000204,parent@example.com,,,,Chu Văn Đạt,
                Mai Nhật Anh,2019-09-28,1D,0900000205,parent@example.com,,,,Mai Thị Thu,
                Cao Gia Bình,2019-10-19,1D,0900000206,parent@example.com,,,,Cao Văn Quang,
                Kiều Thảo My,2019-08-14,1D,0900000207,parent@example.com,,,,Kiều Thị Yến,
                Thái Văn Sơn,PH,1D,0911000201,ph@example.com,,,,,
                Lâm Bảo Châu,2019-02-03,1A,0900000208,parent@example.com,,,,Lâm Văn Hải,
                Huỳnh Gia Kỳ,2019-03-15,1A,0900000209,parent@example.com,,,,Huỳnh Thị Lan,
                Tăng Nhật Hào,2019-05-20,1A,0900000210,parent@example.com,,,,Tăng Văn Bình,
                Diệp Thu Hà,2019-06-09,1A,0900000211,parent@example.com,,,,Diệp Thị Nga,
                Ứng Gia Phát,2019-07-11,1A,0900000212,parent@example.com,,,,Ứng Văn Long,
                Nguyễn Thị Xuân,PH,1A,0911000202,ph@example.com,,,,,
                Trần Minh Khuê,2019-01-10,1E,0900000213,parent@example.com,,,,Trần Văn Phong,
                Lê Bảo Ngọc,2019-03-18,1E,0900000214,parent@example.com,,,,Lê Thị Hương,
                Vương Gia Hưng,2019-08-22,1E,0900000215,parent@example.com,,,,Vương Văn Đức,
                Đỗ Thảo Nhi,2019-04-21,1E,0900000216,parent@example.com,,,,Đỗ Thị Loan,
                Bùi Thị Ngân,PH,1E,0911000203,ph@example.com,,,,,
                Ngô Hải Đăng,2019-11-16,1E,0900000217,parent@example.com,,,,Ngô Văn Tùng,
                Phạm Văn Hòa,PH,1E,0911000204,ph@example.com,,,,,
                Hồ Gia Bảo,2018-08-22,1E,0900000218,parent@example.com,,,,Hồ Thị Thảo,
                Đinh Thục Anh,2019-01-01,1E,0900000219,parent@example.com,,,,Đinh Văn Kiên,
                Trương Thị Vân,PH,1E,0911000205,ph@example.com,,,,,
                Lương Văn Tài,PH,1E,0911000206,ph@example.com,,,,,
                Lý Gia Kiệt,2019-12-09,1G,0900000220,parent@example.com,,,,Lý Văn Thành,
                Chu Bảo Anh,2019-07-03,1G,0900000221,parent@example.com,,,,Chu Thị Hạnh,
                Tô Thị Diễm,2019-12-12,1G,0900000222,parent@example.com,,,,Tô Văn Lâm,
                Vũ Nhật Quang,2019-09-17,1G,0900000223,parent@example.com,,,,Vũ Thị Yến,
                Đặng Thị Thu,PH,1G,0911000207,ph@example.com,,,,,
                Hoàng Văn Nghĩa,PH,1G,0911000208,ph@example.com,,,,,
                Phan Thị Kiều,2019-04-09,1H,0900000224,parent@example.com,,,,Phan Văn Đông,
                Dương Gia Huy,2019-09-20,1H,0900000225,parent@example.com,,,,Dương Thị Hoài,
                Mai Bảo Trân,2019-03-16,1H,0900000226,parent@example.com,,,,Mai Văn Khương,
                Cao Nhật Nam,2019-09-23,1H,0900000227,parent@example.com,,,,Cao Thị Linh,
                Kiều Thảo Ngọc,2019-12-11,1H,0900000228,parent@example.com,,,,Kiều Văn Phong,
                Lâm Thị Thanh,PH,1H,0911000209,ph@example.com,,,,,
                Huỳnh Văn Đạt,PH,1H,0911000210,ph@example.com,,,,,
                Tăng Thị Bích,GVCN,1D+1A+1E+1G+1H,0911000211,gv@example.com,,,,,
                """);

        var parsed = parser.parseWorkbookContent(file, RosterImportScope.STUDENTS);

        assertThat(parsed.students()).hasSize(38);
        assertThat(parsed.accompanying()).hasSize(14);
        assertThat(parsed.accompanying().stream()
                .filter(a -> a.participantRole() == AccompanyingParticipantRole.TEACHER).count()).isZero();
        assertThat(parsed.accompanying().stream()
                .filter(a -> a.participantRole() == AccompanyingParticipantRole.HOMEROOM_TEACHER).count()).isEqualTo(2);
        assertThat(parsed.accompanying().stream()
                .filter(a -> a.participantRole() == AccompanyingParticipantRole.ACCOMPANYING_PARENT).count())
                .isEqualTo(12);

        AccompanyingRowValidator rowValidator = new AccompanyingRowValidator();
        for (AccompanyingRow row : parsed.accompanying()) {
            assertThat(rowValidator.validate(row)).as("row for %s", row.fullName()).isEmpty();
        }
    }

    @Test
    void realWorldAccompanyingFile_afterSplitting_importsSuccessfully() {
        // roster_accompanying_mock.csv (trích 4/14 dòng) — tách riêng từ các dòng PH/GVCN của
        // roster_by_vehicle_mock.csv, dùng header alias tiếng Việt + viết tắt PH/GVCN thật của
        // trường (đã thêm alias cho 2 viết tắt này ở AccompanyingTemplateValidator.parseRole).
        MockMultipartFile file = csv("""
                Họ tên,Vai trò,SĐT,Lớp phụ trách
                Đỗ Thị Hạnh,PH,0911000101,1B
                Lý Văn Đức,PH,0911000102,1C
                Trịnh Thị Kim,GVCN,0911000103,1B+1C
                Tăng Thị Bích,GVCN,0911000211,1D+1A+1E+1G+1H
                """);

        ParsedRosterWorkbook parsed = parser.parseWorkbookContent(file, RosterImportScope.ACCOMPANYING);

        List<AccompanyingRow> rows = parsed.accompanying();
        assertThat(rows).hasSize(4);
        assertThat(rows.get(0).participantRole()).isEqualTo(AccompanyingParticipantRole.ACCOMPANYING_PARENT);
        assertThat(rows.get(2).participantRole()).isEqualTo(AccompanyingParticipantRole.HOMEROOM_TEACHER);
        // "+" trong Lớp phụ trách (GVCN phụ trách nhiều lớp ghép) — regex AccompanyingRowValidator
        // trước đó chặn ký tự này, đã nới để chấp nhận đúng định dạng tài liệu gốc.
        assertThat(rows.get(2).assignedClassName()).isEqualTo("1B+1C");

        AccompanyingRowValidator rowValidator = new AccompanyingRowValidator();
        for (AccompanyingRow row : rows) {
            assertThat(rowValidator.validate(row)).isEmpty();
        }
    }

    private MockMultipartFile csv(String content) {
        return new MockMultipartFile("file", "roster.csv", "text/csv", content.getBytes(StandardCharsets.UTF_8));
    }
}
