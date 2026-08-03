import {
  Bus,
  ClipboardCheck,
  Flag,
  LayoutDashboard,
  MailCheck,
  MapPin,
  Shield,
  StickyNote,
  UserCog,
  Users,
} from 'lucide-react'

/** VentourKid Ops — professional blue, scannable ops UI (ui-ux-pro-max aligned). */
export const OP_PLAN_UI = {
  surface: 'rounded-xl border border-slate-200 bg-white shadow-sm',
  surfaceMuted: 'rounded-xl border border-slate-200 bg-slate-50/80',
  label: 'text-[11px] font-semibold uppercase tracking-wide text-slate-500',
  focusRing: 'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-blue-600/30 focus-visible:ring-offset-2',
  /** Step rail tokens */
  rail: 'rounded-xl border border-slate-200 bg-white shadow-sm',
  railActive: 'bg-blue-50 text-blue-900 ring-1 ring-blue-200',
  railIdle: 'text-slate-600 hover:bg-slate-50 hover:text-slate-900',
}

export const WORKFLOW_STEPS = [
  { key: 'PLANNING', label: 'Lên kế hoạch' },
  { key: 'IN_REVIEW', label: 'Chờ duyệt' },
  { key: 'APPROVED', label: 'Đã duyệt' },
  { key: 'READY', label: 'Sẵn sàng' },
  { key: 'IN_PROGRESS', label: 'Đang diễn ra' },
  { key: 'COMPLETED', label: 'Hoàn tất' },
]

/**
 * Vertical step-rail model for Ops workspace.
 * Primary = numbered prep path; secondary = monitor / optional.
 */
export function buildWorkspaceSteps({ includeInsurance, includeClosing, includeConsent = true }) {
  const primary = [
    { id: 'Tiến độ', icon: LayoutDashboard, group: 'primary', step: 1, hint: 'Tổng quan & bước tiếp theo' },
    { id: 'Danh sách', icon: Users, group: 'primary', step: 2, hint: 'Import, đối chiếu, chốt DS' },
    { id: 'Phân xe', icon: Bus, group: 'primary', step: 3, hint: 'Xếp học sinh vào xe' },
    { id: 'Tài nguyên', icon: UserCog, group: 'primary', step: 4, hint: 'Tracker GPS & hướng dẫn viên' },
    { id: 'Lịch trình', icon: MapPin, group: 'primary', step: 5, hint: 'Checkpoint, toạ độ, suất ăn' },
    { id: 'Chuẩn bị', icon: ClipboardCheck, group: 'primary', step: 6, hint: 'Checklist việc quan trọng' },
    { id: 'Sẵn sàng', icon: ClipboardCheck, group: 'primary', step: 7, hint: 'Khoá kế hoạch / bắt đầu' },
  ]

  const secondary = [
    { id: 'Người đi kèm', icon: Users, group: 'secondary', hint: 'GV / phụ huynh đi kèm' },
    { id: 'Lưu ý đặc biệt', icon: StickyNote, group: 'secondary', hint: 'Y tế, dị ứng, ghi chú' },
  ]
  if (includeConsent) {
    secondary.push({ id: 'Đồng thuận', icon: MailCheck, group: 'secondary', hint: 'Theo dõi consent & khuôn mặt' })
  }
  if (includeInsurance) {
    secondary.push({ id: 'Bảo hiểm', icon: Shield, group: 'secondary', hint: 'Hồ sơ bảo hiểm chuyến' })
  }
  if (includeClosing) {
    secondary.push({ id: 'Báo cáo sau tour', icon: Flag, group: 'secondary', hint: 'Closing checklist' })
  }

  return { primary, secondary, all: [...primary, ...secondary] }
}

/** @deprecated Prefer buildWorkspaceSteps — kept for any leftover callers. */
export function buildWorkspaceTabs(opts) {
  return buildWorkspaceSteps(opts).all
}

export function tabDividerBefore(tab, prevTab) {
  if (!prevTab) return false
  return tab.group !== prevTab.group
}
