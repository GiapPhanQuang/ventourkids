# Bộ File Excel Kiểm Thử End-to-End (E2E) cho Tính năng Import Danh sách học sinh

Thư mục này chứa **7 file Excel (`.xlsx`)** được thiết kế riêng để kiểm thử bao phủ toàn bộ các kịch bản thực tế (thành công 100%, thành công một phần, thất bại, kiểm tra bảo mật Formula Injection, trùng lặp...).

---

## Danh sách file & Kịch bản kiểm thử

### 1. `01_roster_success_100_percent.xlsx`
- **Mục đích**: Kiểm thử import **thành công 100% (`SUCCESS`)**.
- **Tiêu đề cột (Header)**: `fullName`, `className`, `dateOfBirth`, `parentPhone`, `studentCode`, `gender`, `notes`
- **Dữ liệu**: 5 học sinh hợp lệ thuộc 2 lớp (`6A1` và `6A2`).
- **Kết quả mong đợi**:
  - Trạng thái phản hồi: `SUCCESS` (HTTP 201 Created).
  - `successRows = 5`, `failedRows = 0`.
  - Dữ liệu học sinh được mã hóa và lưu vào bảng Booking Roster.

---

### 2. `02_roster_partial_success.xlsx`
- **Mục đích**: Kiểm thử import **thành công một phần (`PARTIAL_SUCCESS`)** – có dòng đúng, có dòng lỗi nghiệp vụ.
- **Dữ liệu 5 dòng**:
  - Dòng 1 (Hợp lệ): `Nguyễn Văn An`, lớp `6A1`, ngày sinh `2015-05-10`, SĐT `0901234567`
  - Dòng 2 (Lỗi): Thiếu trường `fullName` -> Báo lỗi `ROSTER_REQUIRED_FIELD_MISSING`
  - Dòng 3 (Lỗi): SĐT sai định dạng (`sdt_sai_123`) -> Báo lỗi `ROSTER_INVALID_PARENT_PHONE`
  - Dòng 4 (Lỗi): Ngày sinh tương lai (`2030-01-01`) -> Báo lỗi `ROSTER_INVALID_DATE_OF_BIRTH`
  - Dòng 5 (Hợp lệ): `Phạm Mai Dung`, lớp `6A2`, ngày sinh `2015-11-20`, SĐT `0904444444`
- **Kết quả mong đợi**:
  - Trạng thái phản hồi: `PARTIAL_SUCCESS` (HTTP 200 OK).
  - `successRows = 2`, `failedRows = 3`.
  - Danh sách `errors` trả về chi tiết 3 dòng lỗi (Dòng 2, 3, 4) kèm mã lỗi rõ ràng.

---

### 3. `03_roster_failed_all_invalid.xlsx`
- **Mục đích**: Kiểm thử import **thất bại hoàn toàn (`FAILED`)** do 100% dòng dữ liệu không hợp lệ.
- **Kết quả mong đợi**:
  - Trạng thái phản hồi: HTTP `400 Bad Request`.
  - Lỗi `ROSTER_ALL_ROWS_INVALID` ("All roster rows are invalid").

---

### 4. `04_roster_failed_formula_injection.xlsx`
- **Mục đích**: Kiểm thử bảo mật chống **Formula Injection** trong Excel.
- **Dữ liệu**: Ô đầu tiên chứa công thức Excel (`=CONCATENATE(...)`).
- **Kết quả mong đợi**:
  - Trạng thái phản hồi: HTTP `400 Bad Request`.
  - Lỗi `ROSTER_UPLOAD_SECURITY_REJECTED` ("Roster cell formulas are not allowed").

---

### 5. `05_roster_failed_header_mismatch.xlsx`
- **Mục đích**: Kiểm thử file có tiêu đề cột không khớp mẫu chuẩn (`ROSTER_TEMPLATE_MISMATCH`).
- **Dữ liệu**: Tiêu đề cột `TenHocSinh_KhongDung`, `LopHoc_KhongDung`...
- **Kết quả mong đợi**:
  - Trạng thái phản hồi: HTTP `400 Bad Request`.
  - Lỗi `ROSTER_TEMPLATE_MISMATCH` do không tìm thấy đủ 4 cột bắt buộc (`fullName`, `className`, `dateOfBirth`, `parentPhone`).

---

### 6. `06_roster_duplicate_in_file.xlsx`
- **Mục đích**: Kiểm thử phát hiện học sinh **trùng lặp ngay trong cùng file** (`ROSTER_DUPLICATE_STUDENT`).
- **Dữ liệu**: Dòng 1 và Dòng 2 có cùng thông tin học sinh (`Nguyễn Văn An`, ngày sinh `2015-05-10`, SĐT `0901234567`).
- **Kết quả mong đợi**:
  - Dòng 1 import thành công.
  - Dòng 2 bị từ chối với lỗi `ROSTER_DUPLICATE_STUDENT` ("Student is duplicated in this booking roster").

---

### 7. `07_roster_vietnamese_header_success.xlsx`
- **Mục đích**: Kiểm thử hỗ trợ **tiêu đề cột tiếng Việt** (`họ tên`, `lớp`, `ngày sinh`, `sđt phụ huynh`, `mã học sinh`, `ghi chú`).
- **Kết quả mong đợi**:
  - Trạng thái phản hồi: `SUCCESS` (HTTP 201 Created).
  - Tự động ánh xạ bí danh tiếng Việt sang các trường chuẩn.

---

## Hướng dẫn sử dụng để kiểm thử trên Web Frontend (`ventourkid-web`)

1. Mở ứng dụng Web và đăng nhập tài khoản đại diện trường học / Admin.
2. Vào trang **Quản lý Danh sách Học sinh (Student Roster Page)** của một Booking.
3. Nhấn **Import Roster**, lần lượt kéo-thả từng file `.xlsx` trong thư mục này vào hộp thoại upload để kiểm tra hành vi của UI và thông báo trả về.
