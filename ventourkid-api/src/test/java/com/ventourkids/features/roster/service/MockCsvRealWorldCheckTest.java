package com.ventourkids.features.roster.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.roster.dto.AccompanyingRow;
import com.ventourkids.features.roster.dto.ParsedRosterWorkbook;
import com.ventourkids.features.roster.dto.RosterErrorCode;
import com.ventourkids.features.roster.dto.RosterImportScope;
import com.ventourkids.features.roster.entity.AccompanyingParticipantRole;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Regression cho `06-Testing/mock-data/roster_by_vehicle_mock.csv` + `roster_accompanying_mock.csv`
 * (2026-07-24) — file mock mô phỏng đúng khung 1 tài liệu trường gửi thật. Xác nhận bằng code thật
 * (không suy đoán) 3 điểm ma sát đã ghi trong file mock: tên cột thật không khớp alias, định dạng
 * ngày DD/M/YYYY của ảnh gốc không khớp parser hiện tại (dù có lưới an toàn ở RosterRowValidator,
 * không mất dữ liệu), và dòng PH/GVCN gộp chung bảng học sinh không import được — phải tách file
 * riêng (test thứ 3, thay cho suy đoán trước đó).
 */
class MockCsvRealWorldCheckTest {
    private final RosterFileParser parser = new RosterFileParser(
            new RosterTemplateValidator(), new AccompanyingTemplateValidator());

    @Test
    void realWorldHeader_missingRequiredColumns() {
        // Đúng 4 dòng đầu của file mock thật (header + 3 dòng học sinh của Xe Số 01).
        MockMultipartFile file = csv("""
                TT,Xe,Họ và tên HS,Ngày sinh,Lớp,Tên phụ huynh,Quan hệ với HS,SĐT phụ huynh,Lưu ý đặc biệt
                1,Xe Số 01: Lớp 1B+1C,Đinh Gia Bảo,14/03/2019,1B,Đinh Văn Long,Bố,0900000101,
                2,Xe Số 01: Lớp 1B+1C,Nguyễn Bảo Ngọc,22/06/2019,1B,Nguyễn Thị Hoa,Mẹ,0900000102,Dị ứng đậu phộng
                3,Xe Số 01: Lớp 1B+1C,Trần Gia Hân,08/09/2019,1B,Trần Văn Nam,Bố,0900000103,
                """);

        AppException ex = assertThrows(AppException.class, () -> parser.parse(file));

        // "Họ và tên HS" không khớp alias fullName; identityNumber/studentCode/gender còn thiếu
        // hẳn — tài liệu trường gửi thật không có 3 cột này, không phải chỉ lệch tên cột.
        assertThat(ex.getCode()).isEqualTo("ROSTER_TEMPLATE_MISMATCH");
        assertThat(ex.getMessage()).contains("fullName", "identityNumber", "studentCode", "gender");
    }

    @Test
    void realWorldDateFormat_rejectedByRowValidatorNotSilentlyCorrupted() {
        // Đủ 7 cột bắt buộc (identityNumber/studentCode/gender để trống — đúng thực tế tài liệu
        // gốc không có 3 cột này) để cô lập riêng vấn đề định dạng ngày DD/M/YYYY như ảnh gốc.
        MockMultipartFile file = csv("""
                Họ tên,Ngày sinh,Lớp,SĐT phụ huynh,Mã định danh,Mã HS,Giới tính,Tên phụ huynh
                Vương Gia Hưng,22/8/2019,1E,0900000215,,,,Vương Văn Đức
                """);

        var rows = parser.parse(file);
        // parseDate() trả LocalDate.MAX khi parse lỗi thay vì throw ngay — nhưng RosterRowValidator
        // coi mọi ngày sau hôm nay là không hợp lệ nên vẫn bắt được, không lưu sai ngày sinh âm
        // thầm. Chỉ là thông báo lỗi ("ngày sinh không hợp lệ") không nói rõ nguyên nhân thật là
        // sai định dạng DD/M/YYYY thay vì yyyy-MM-dd — vấn đề UX, không phải mất dữ liệu.
        assertThat(rows.get(0).dateOfBirth()).isEqualTo(LocalDate.MAX);

        var rowErrors = new RosterRowValidator().validate(rows.get(0));
        assertThat(rowErrors).anySatisfy(e -> assertThat(e.code())
                .isEqualTo(RosterErrorCode.ROSTER_INVALID_DATE_OF_BIRTH));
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
                Họ tên,Ngày sinh,Lớp,SĐT phụ huynh,Mã định danh,Mã HS,Giới tính,Tên phụ huynh,Ghi chú
                Đinh Gia Bảo,2019-03-14,1B,0900000101,,,,Đinh Văn Long,
                Nguyễn Bảo Ngọc,2019-06-22,1B,0900000102,,,,Nguyễn Thị Hoa,
                Trần Gia Hân,2019-09-08,1B,0900000103,,,,Trần Văn Nam,
                Lê Đức Anh,2019-11-30,1B,0900000104,,,,Lê Thị Lan,
                Phạm Thảo Vy,2019-02-17,1B,0900000105,,,,Phạm Văn Sơn,
                Hoàng Nhật Minh,2019-04-25,1C,0900000106,,,,Hoàng Thị Mai,
                Vũ Khánh Linh,2019-07-12,1C,0900000107,,,,Vũ Văn Hùng,
                Đặng Anh Tuấn,2019-10-19,1C,0900000108,,,,Đặng Thị Huyền,
                Bùi Thu Trang,2019-12-05,1C,0900000109,,,,Bùi Văn Phúc,
                Ngô Hoàng Long,2019-01-28,1C,0900000110,,,,Ngô Thị Nga,
                Đỗ Thị Hạnh,PH,1B,0911000101,,,,,
                Lý Văn Đức,PH,1C,0911000102,,,,,
                Trịnh Thị Kim,GVCN,1B+1C,0911000103,,,,,
                Phan Gia Bảo,2019-05-31,1D,0900000201,,,,Phan Văn Khoa,
                Dương Thị Yến,2019-08-06,1D,0900000202,,,,Dương Văn Tâm,
                Tô Gia Huy,2019-07-26,1D,0900000203,,,,Tô Thị Hằng,
                Chu Bảo Trâm,2019-07-26,1D,0900000204,,,,Chu Văn Đạt,
                Mai Nhật Anh,2019-09-28,1D,0900000205,,,,Mai Thị Thu,
                Cao Gia Bình,2019-10-19,1D,0900000206,,,,Cao Văn Quang,
                Kiều Thảo My,2019-08-14,1D,0900000207,,,,Kiều Thị Yến,
                Thái Văn Sơn,PH,1D,0911000201,,,,,
                Lâm Bảo Châu,2019-02-03,1A,0900000208,,,,Lâm Văn Hải,
                Huỳnh Gia Kỳ,2019-03-15,1A,0900000209,,,,Huỳnh Thị Lan,
                Tăng Nhật Hào,2019-05-20,1A,0900000210,,,,Tăng Văn Bình,
                Diệp Thu Hà,2019-06-09,1A,0900000211,,,,Diệp Thị Nga,
                Ứng Gia Phát,2019-07-11,1A,0900000212,,,,Ứng Văn Long,
                Nguyễn Thị Xuân,PH,1A,0911000202,,,,,
                Trần Minh Khuê,2019-01-10,1E,0900000213,,,,Trần Văn Phong,
                Lê Bảo Ngọc,2019-03-18,1E,0900000214,,,,Lê Thị Hương,
                Vương Gia Hưng,2019-08-22,1E,0900000215,,,,Vương Văn Đức,
                Đỗ Thảo Nhi,2019-04-21,1E,0900000216,,,,Đỗ Thị Loan,
                Bùi Thị Ngân,PH,1E,0911000203,,,,,
                Ngô Hải Đăng,2019-11-16,1E,0900000217,,,,Ngô Văn Tùng,
                Phạm Văn Hòa,PH,1E,0911000204,,,,,
                Hồ Gia Bảo,2018-08-22,1E,0900000218,,,,Hồ Thị Thảo,
                Đinh Thục Anh,2019-01-01,1E,0900000219,,,,Đinh Văn Kiên,
                Trương Thị Vân,PH,1E,0911000205,,,,,
                Lương Văn Tài,PH,1E,0911000206,,,,,
                Lý Gia Kiệt,2019-12-09,1G,0900000220,,,,Lý Văn Thành,
                Chu Bảo Anh,2019-07-03,1G,0900000221,,,,Chu Thị Hạnh,
                Tô Thị Diễm,2019-12-12,1G,0900000222,,,,Tô Văn Lâm,
                Vũ Nhật Quang,2019-09-17,1G,0900000223,,,,Vũ Thị Yến,
                Đặng Thị Thu,PH,1G,0911000207,,,,,
                Hoàng Văn Nghĩa,PH,1G,0911000208,,,,,
                Phan Thị Kiều,2019-04-09,1H,0900000224,,,,Phan Văn Đông,
                Dương Gia Huy,2019-09-20,1H,0900000225,,,,Dương Thị Hoài,
                Mai Bảo Trân,2019-03-16,1H,0900000226,,,,Mai Văn Khương,
                Cao Nhật Nam,2019-09-23,1H,0900000227,,,,Cao Thị Linh,
                Kiều Thảo Ngọc,2019-12-11,1H,0900000228,,,,Kiều Văn Phong,
                Lâm Thị Thanh,PH,1H,0911000209,,,,,
                Huỳnh Văn Đạt,PH,1H,0911000210,,,,,
                Tăng Thị Bích,GVCN,1D+1A+1E+1G+1H,0911000211,,,,,
                """);

        var parsed = parser.parseWorkbookContent(file, RosterImportScope.STUDENTS);

        assertThat(parsed.students()).hasSize(38);
        assertThat(parsed.accompanying()).hasSize(14);
        assertThat(parsed.accompanying().stream()
                .filter(a -> a.participantRole() == AccompanyingParticipantRole.TEACHER).count()).isEqualTo(2);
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
        assertThat(rows.get(2).participantRole()).isEqualTo(AccompanyingParticipantRole.TEACHER);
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
