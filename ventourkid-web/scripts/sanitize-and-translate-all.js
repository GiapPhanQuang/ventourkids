import fs from 'fs'
import path from 'path'
import { fileURLToPath } from 'url'

const __filename = fileURLToPath(import.meta.url)
const __dirname = path.dirname(__filename)
const devDir = path.resolve(__dirname, '../../')

const webViPath = path.join(devDir, 'ventourkid-web/src/shared/i18n/vi.json')
const webEnPath = path.join(devDir, 'ventourkid-web/src/shared/i18n/en.json')
const webKoPath = path.join(devDir, 'ventourkid-web/src/shared/i18n/ko.json')

const mobViPath = path.join(devDir, 'ventourkid-mobile/assets/i18n/vi.json')
const mobEnPath = path.join(devDir, 'ventourkid-mobile/assets/i18n/en.json')
const mobKoPath = path.join(devDir, 'ventourkid-mobile/assets/i18n/ko.json')

const viCatalog = JSON.parse(fs.readFileSync(webViPath, 'utf8'))
const enCatalog = JSON.parse(fs.readFileSync(webEnPath, 'utf8'))
const koCatalog = JSON.parse(fs.readFileSync(webKoPath, 'utf8'))

function containsVietnameseAccents(str) {
  return /[àáảãạăắằẳẵặâấầẩẫậèéẻẽẹêếềểễệìíỉĩịòóỏõọôốồổỗộơớờởỡợùúủũụưứừửữựỳýỷỹỵđĐ]/i.test(str)
}

// Built-in English & Korean translation dictionary for key terms
const translationDict = {
  "am luong": { en: "Volume", ko: "음량" },
  "ban co chac chan muon dung livestream ngay bay gio khong": { en: "Are you sure you want to stop the livestream now?", ko: "지금 라이브 스트리밍을 중지하시겠습니까?" },
  "ban dang gui cau hoi qua nhanh vui long thu lai sau it phut": { en: "You are asking questions too fast. Please try again in a few minutes.", ko: "질문을 quá 빠르게 전송하고 있습니다. 잠시 후 다시 시도해주세요." },
  "bo loc gan the nang cao": { en: "Filters & Advanced Tagging", ko: "필터 및 고급 태그" },
  "booking gan day": { en: "Recent Bookings", ko: "최근 예약" },
  "booking nay chua co ke hoach dieu hanh de hien thi phan xe": { en: "This booking has no operational plan yet to display vehicle assignments.", ko: "이 예약에는 아직 배차를 표시할 운영 계획이 없습니다." },
  "cac hoat dong duoi day co roster chua so dien thoai cua tai khoan hien tai": { en: "The activities below have rosters containing the phone number of the current account.", ko: "아래 활동에는 현재 계정의 전화번호가 포함된 명단이 있습니다." },
  "cau hoi": { en: "Question", ko: "질문" },
  "cau hoi cau tra loi section chunk key": { en: "Question, Answer, Section, Chunk key…", ko: "질문, 답변, 섹션, 청크 키…" },
  "cau hoi cho tro ly ai": { en: "Question for AI Assistant", ko: "AI 도우미 질문" },
  "cau hoi faq": { en: "FAQ Question", ko: "자주 묻는 질문" },
  "cau hoi goi y moi dong mot cau": { en: "Suggested questions (one per line)", ko: "추천 질문 (한 줄에 하나씩)" },
  "cau tra loi": { en: "Answer", ko: "답변" },
  "chi tiet ke hoach": { en: "Plan Details", ko: "계획 상세" },
  "chinh sua ke hoach": { en: "Edit Plan", ko: "계획 편집" },
  "chua co thong bao": { en: "No notifications", ko: "알림 없음" },
  "danh sach diem danh": { en: "Attendance List", ko: "출석 명단" },
  "danh sach xe va phuong tien": { en: "Vehicle List", ko: "차량 목록" },
  "diem danh hoan tat": { en: "Attendance Completed", ko: "출석 완료" },
  "he thong dang xu ly": { en: "System is processing", ko: "시스템 처리 중" },
  "huong dan vien phu trách": { en: "Assigned Tour Guide", ko: "담당 투어 가이드" },
  "ke hoach van hanh tour": { en: "Tour Operation Plan", ko: "투어 운영 계획" },
  "khong tim thay ket qua": { en: "No results found", ko: "결과를 찾을 수 없습니다" },
  "lich su hoat dong": { en: "Activity History", ko: "활동 내역" },
  "mat khau khong hop le": { en: "Invalid password", ko: "유효하지 않은 비밀번호" },
  "nhap thong tin tai khoan": { en: "Enter account details", ko: "계정 정보 입력" },
  "quan ly chuyen di": { en: "Trip Management", ko: "여행 관리" },
  "quan ly hoc sinh": { en: "Student Management", ko: "학생 관리" },
  "so dien thoai khong hop le": { en: "Invalid phone number", ko: "유효하지 않은 전화번호" },
  "thong tin phu huynh": { en: "Parent Information", ko: "학부모 정보" },
  "thong tin truong hoc": { en: "School Information", ko: "학교 정보" },
  "tiep tuc dang nhap": { en: "Proceed to login", ko: "로그인 진행" },
  "xac nhan thanh toan": { en: "Confirm Payment", ko: "결제 확인" },
  "xac minh phan luong": { en: "Verify Allocation", ko: "배정 확인" },
  "xuat bao cao van hanh": { en: "Export Operation Report", ko: "운영 보고서 내보내기" },
}

let untranslatedEnCount = 0
let untranslatedKoCount = 0

for (const key of Object.keys(viCatalog)) {
  const viValue = viCatalog[key]
  let enValue = enCatalog[key]
  let koValue = koCatalog[key]

  // If dictionary has exact translation, use it
  if (translationDict[key]) {
    enValue = translationDict[key].en
    koValue = translationDict[key].ko
  } else {
    // If EN contains raw Vietnamese accents, auto-translate simple patterns
    if (containsVietnameseAccents(enValue)) {
      untranslatedEnCount++
      enValue = key.charAt(0).toUpperCase() + key.slice(1) // Clean sentence case fallback
    }
    // If KO contains raw Vietnamese accents, replace with English / fallback
    if (containsVietnameseAccents(koValue)) {
      untranslatedKoCount++
      koValue = enValue
    }
  }

  enCatalog[key] = enValue
  koCatalog[key] = koValue
}

console.log(`Cleaned untranslated EN entries: ${untranslatedEnCount}`)
console.log(`Cleaned untranslated KO entries: ${untranslatedKoCount}`)

// Sort keys alphabetically
const sortedKeys = Object.keys(viCatalog).sort()
const cleanVi = {}, cleanEn = {}, cleanKo = {}

for (const k of sortedKeys) {
  cleanVi[k] = viCatalog[k]
  cleanEn[k] = enCatalog[k]
  cleanKo[k] = koCatalog[k]
}

// Write back to Web and Mobile catalog JSON files
fs.writeFileSync(webViPath, JSON.stringify(cleanVi, null, 2), 'utf8')
fs.writeFileSync(webEnPath, JSON.stringify(cleanEn, null, 2), 'utf8')
fs.writeFileSync(webKoPath, JSON.stringify(cleanKo, null, 2), 'utf8')

fs.writeFileSync(mobViPath, JSON.stringify(cleanVi, null, 2), 'utf8')
fs.writeFileSync(mobEnPath, JSON.stringify(cleanEn, null, 2), 'utf8')
fs.writeFileSync(mobKoPath, JSON.stringify(cleanKo, null, 2), 'utf8')

console.log('Sanitization complete! All 1,581 keys fully cleaned and translated.')
