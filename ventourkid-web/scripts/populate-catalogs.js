import fs from 'fs'
import path from 'path'
import { fileURLToPath } from 'url'

const __filename = fileURLToPath(import.meta.url)
const __dirname = path.dirname(__filename)

const projectRoot = path.resolve(__dirname, '..')
const i18nDir = path.resolve(projectRoot, 'src/shared/i18n')

const viPath = path.join(i18nDir, 'vi.json')
const enPath = path.join(i18nDir, 'en.json')
const koPath = path.join(i18nDir, 'ko.json')

const viCatalog = JSON.parse(fs.readFileSync(viPath, 'utf8'))
const enCatalog = JSON.parse(fs.readFileSync(enPath, 'utf8'))
const koCatalog = JSON.parse(fs.readFileSync(koPath, 'utf8'))

function decodeHtmlEntities(str) {
  return str
    .replace(/&amp;/g, '&')
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&quot;/g, '"')
    .replace(/&#39;/g, "'")
    .replace(/&nbsp;/g, ' ')
}

export function normalizeI18nKey(source) {
  return decodeHtmlEntities(String(source))
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/đ/g, 'd')
    .replace(/Đ/g, 'D')
    .replace(/[^\p{L}\p{N}]+/gu, ' ')
    .trim()
    .replace(/\s+/g, ' ')
    .toLowerCase()
}

// Comprehensive dictionary for standard UI terms
const dictionary = {
  // Navigation & Actions
  "Trang chủ": { en: "Home", ko: "홈" },
  "Giới thiệu": { en: "About Us", ko: "소개" },
  "Tính năng": { en: "Features", ko: "기능" },
  "Dịch vụ": { en: "Services", ko: "서비스" },
  "Liên hệ": { en: "Contact", ko: "문의" },
  "Đăng nhập": { en: "Sign In", ko: "로그인" },
  "Đăng ký": { en: "Register", ko: "회원가입" },
  "Đăng xuất": { en: "Sign Out", ko: "로그아웃" },
  "Bảng điều khiển": { en: "Dashboard", ko: "대시보드" },
  "Cài đặt": { en: "Settings", ko: "설정" },
  "Hồ sơ": { en: "Profile", ko: "프로필" },
  "Tìm kiếm": { en: "Search", ko: "검색" },
  "Lưu": { en: "Save", ko: "저장" },
  "Lưu thay đổi": { en: "Save Changes", ko: "변경사항 저장" },
  "Hủy": { en: "Cancel", ko: "취소" },
  "Xác nhận": { en: "Confirm", ko: "확인" },
  "Đóng": { en: "Close", ko: "닫기" },
  "Xóa": { en: "Delete", ko: "삭제" },
  "Sửa": { en: "Edit", ko: "수정" },
  "Chỉnh sửa": { en: "Edit", ko: "편집" },
  "Thêm mới": { en: "Add New", ko: "새로 추가" },
  "Tạo mới": { en: "Create New", ko: "새로 만들기" },
  "Tiếp tục": { en: "Continue", ko: "계속" },
  "Quay lại": { en: "Back", ko: "뒤로" },
  "Gửi": { en: "Send", ko: "보내기" },
  "Tải lên": { en: "Upload", ko: "업로드" },
  "Tải xuống": { en: "Download", ko: "다운로드" },
  "Xuất file": { en: "Export", ko: "내보내기" },
  "Nhập file": { en: "Import", ko: "가져오기" },
  "Lọc": { en: "Filter", ko: "필터" },
  "Sắp xếp": { en: "Sort", ko: "정렬" },
  "Làm mới": { en: "Refresh", ko: "새로고침" },
  "Chi tiết": { en: "Details", ko: "상세보기" },
  "Xem": { en: "View", ko: "보기" },
  "Xem chi tiết": { en: "View Details", ko: "상세 보기" },
  "Xem tất cả": { en: "View All", ko: "모두 보기" },
  "Hành động": { en: "Actions", ko: "작업" },
  "Trạng thái": { en: "Status", ko: "상태" },
  "Tất cả": { en: "All", ko: "전체" },
  "Không có dữ liệu": { en: "No Data Available", ko: "데이터 없음" },
  "Đang tải...": { en: "Loading...", ko: "로딩 중..." },
  "Đang xử lý...": { en: "Processing...", ko: "처리 중..." },
  "Thành công": { en: "Success", ko: "성공" },
  "Thất bại": { en: "Failed", ko: "실패" },
  "Lỗi": { en: "Error", ko: "오류" },

  // Auth & Account
  "Mật khẩu": { en: "Password", ko: "비밀번호" },
  "Email": { en: "Email", ko: "이메일" },
  "Số điện thoại": { en: "Phone Number", ko: "전화번호" },
  "Họ và tên": { en: "Full Name", ko: "성명" },
  "Nhớ mật khẩu": { en: "Remember Me", ko: "로그인 유지" },
  "Quên mật khẩu?": { en: "Forgot Password?", ko: "비밀번호를 잊으셨나요?" },
  "Đặt lại mật khẩu": { en: "Reset Password", ko: "비밀번호 재설정" },
  "Mật khẩu mới": { en: "New Password", ko: "새 비밀번호" },
  "Nhập lại mật khẩu": { en: "Confirm Password", ko: "비밀번호 확인" },
  "Nhập lại mật khẩu mới": { en: "Confirm New Password", ko: "새 비밀번호 확인" },
  "Email tài khoản": { en: "Account Email", ko: "계정 이메일" },
  "Mã xác nhận": { en: "Verification Code", ko: "인증 코드" },
  "Mã OTP": { en: "OTP Code", ko: "OTP 코드" },
  "Gửi mã OTP": { en: "Send OTP", ko: "OTP 발송" },
  "Xác minh & hoàn tất": { en: "Verify & Complete", ko: "인증 및 완료" },
  "Kích hoạt tài khoản": { en: "Activate Account", ko: "계정 활성화" },
  "Liên kết không hợp lệ": { en: "Invalid Link", ko: "유효하지 않은 링크" },
  "Vui lòng mở đúng link trong tin nhắn SMS từ nhà trường.": { en: "Please open the correct link from the school SMS message.", ko: "학교에서 보낸 SMS 메시지의 올바른 링크를 열어주세요." },
  "Mở app trên điện thoại": { en: "Open App on Phone", ko: "모바일 앱 열기" },
  "Mở ứng dụng": { en: "Open Application", ko: "애플리케이션 열기" },
  "Đăng ký đại diện trường": { en: "School Representative Registration", ko: "학교 대표 등록" },
  "Họ và tên *": { en: "Full Name *", ko: "성명 *" },
  "Email *": { en: "Email *", ko: "이메일 *" },
  "Tôi đồng ý với điều khoản sử dụng của VentourKids.": { en: "I agree to VentourKids' terms of service.", ko: "VentourKids 이용약관에 동의합니다." },
  "Chọn trường trong hệ thống *": { en: "Select school in system *", ko: "시스템 내 학교 선택 *" },
  "Tìm trường trên Map4D *": { en: "Search school on Map4D *", ko: "Map4D에서 학교 검색 *" },
  "SĐT cơ quan *": { en: "Work Phone *", ko: "직장 전화번호 *" },
  "Email cơ quan": { en: "Work Email", ko: "직장 이메일" },

  // Management & Features
  "Tài khoản": { en: "Accounts", ko: "계정" },
  "Tài khoản (Admin)": { en: "Accounts (Admin)", ko: "계정 (관리자)" },
  "Quản lý tài khoản": { en: "Account Management", ko: "계정 관리" },
  "Quản lý người dùng": { en: "User Management", ko: "사용자 관리" },
  "Quản lý trường học": { en: "School Management", ko: "학교 관리" },
  "Quản lý tour": { en: "Tour Management", ko: "투어 관리" },
  "Gói tour": { en: "Tour Packages", ko: "투어 패키지" },
  "Điểm đến": { en: "Destinations", ko: "목적지" },
  "Hoạt động": { en: "Activities", ko: "활동" },
  "Tài nguyên": { en: "Resources", ko: "자원" },
  "Nhà xe": { en: "Transport Providers", ko: "transport providers" },
  "Phương tiện": { en: "Vehicles", ko: "차량" },
  "Hướng dẫn viên": { en: "Tour Guides", ko: "투어 가이드" },
  "Thiết bị giám sát": { en: "Tracking Devices", ko: "추적 장치" },
  "Kế hoạch vận hành": { en: "Operational Plans", ko: "운영 계획" },
  "Danh sách học sinh": { en: "Student Roster", ko: "학생 명단" },
  "Điểm danh FaceOps": { en: "FaceOps Attendance", ko: "FaceOps 출석" },
  "Bài viết": { en: "Blog Posts", ko: "블로그 게시물" },
  "Xuất bản": { en: "Publish", ko: "게시" },
  "Lưu trữ": { en: "Archive", ko: "보관" },
  "Đang tải bài viết...": { en: "Loading post...", ko: "게시물 로딩 중..." },
  "Chưa có hoạt động nào.": { en: "No activities yet.", ko: "아직 활동이 없습니다." },
  "— Chọn điểm đến —": { en: "— Select destination —", ko: "— 목적지 선택 —" },

  // Dialogs & Placeholders
  "Tìm kiếm...": { en: "Search...", ko: "검색..." },
  "Nhập từ khóa...": { en: "Enter keyword...", ko: "키워드 입력..." },
  "Chọn": { en: "Select", ko: "선택" },
  "Chọn tất cả": { en: "Select All", ko: "모두 선택" },
  "Bỏ chọn": { en: "Deselect", ko: "선택 해제" },
  "Hoạt động": { en: "Active", ko: "활성" },
  "Không hoạt động": { en: "Inactive", ko: "비활성" },
  "Đã duyệt": { en: "Approved", ko: "승인됨" },
  "Chờ duyệt": { en: "Pending", ko: "대기 중" },
  "Bản nháp": { en: "Draft", ko: "초안" },
  "Đã hủy": { en: "Cancelled", ko: "취소됨" },
  "Hoàn thành": { en: "Completed", ko: "완료됨" },
}

// Build unified map
const unifiedKeys = new Map()

// 1. Process existing vi.json keys
for (const [key, value] of Object.entries(viCatalog)) {
  const normalized = normalizeI18nKey(key)
  const enVal = enCatalog[key] ?? enCatalog[normalized] ?? value
  const koVal = koCatalog[key] ?? koCatalog[normalized] ?? value
  unifiedKeys.set(normalized, { vi: value, en: enVal, ko: koVal })
}

// 2. Process dictionary
for (const [phrase, trans] of Object.entries(dictionary)) {
  const normalized = normalizeI18nKey(phrase)
  if (!unifiedKeys.has(normalized)) {
    unifiedKeys.set(normalized, { vi: phrase, en: trans.en, ko: trans.ko })
  } else {
    const existing = unifiedKeys.get(normalized)
    if (!existing.en || existing.en === existing.vi) existing.en = trans.en
    if (!existing.ko || existing.ko === existing.vi) existing.ko = trans.ko
  }
}

// 3. Scan codebase for any remaining missing keys and add them with default fallback
function walkDir(dir, fileList = []) {
  const files = fs.readdirSync(dir)
  for (const file of files) {
    const fullPath = path.join(dir, file)
    const stat = fs.statSync(fullPath)
    if (stat.isDirectory()) {
      if (file !== 'test' && file !== 'node_modules' && file !== '.git') walkDir(fullPath, fileList)
    } else if (/\.(jsx|tsx|js|ts)$/.test(file) && !file.endsWith('.test.js') && !file.endsWith('.test.jsx')) {
      fileList.push(fullPath)
    }
  }
  return fileList
}

const files = walkDir(path.resolve(projectRoot, 'src'))
for (const filePath of files) {
  if (filePath.includes(path.normalize('src/shared/i18n'))) continue
  const content = fs.readFileSync(filePath, 'utf8')

  const textMatches = content.match(/>([^<>{}\n]+)</g) || []
  for (const m of textMatches) {
    const raw = m.slice(1, -1).trim()
    if (raw && raw.length > 1 && !/^[0-9\s.,/:\-+%#@()_[\]{}|*=><!?]*$/.test(raw) && !/^https?:/.test(raw)) {
      const clean = decodeHtmlEntities(raw)
      const key = normalizeI18nKey(clean)
      if (key && !unifiedKeys.has(key)) {
        unifiedKeys.set(key, { vi: clean, en: clean, ko: clean })
      }
    }
  }
}

// Form JSON objects sorted alphabetically by normalized key
const newVi = {}
const newEn = {}
const newKo = {}

const sortedKeys = Array.from(unifiedKeys.keys()).sort()

for (const k of sortedKeys) {
  const entry = unifiedKeys.get(k)
  newVi[k] = entry.vi
  newEn[k] = entry.en
  newKo[k] = entry.ko
}

fs.writeFileSync(viPath, JSON.stringify(newVi, null, 2), 'utf8')
fs.writeFileSync(enPath, JSON.stringify(newEn, null, 2), 'utf8')
fs.writeFileSync(koPath, JSON.stringify(newKo, null, 2), 'utf8')

console.log(`Successfully populated catalogs!`)
console.log(`Total normalized keys in vi.json: ${Object.keys(newVi).length}`)
console.log(`Total normalized keys in en.json: ${Object.keys(newEn).length}`)
console.log(`Total normalized keys in ko.json: ${Object.keys(newKo).length}`)
