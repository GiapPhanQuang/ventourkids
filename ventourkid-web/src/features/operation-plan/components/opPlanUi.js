import {
  Bus,
  ClipboardCheck,
  Flag,
  LayoutDashboard,
  MapPin,
  Shield,
  StickyNote,
  UserCog,
  Users,
} from 'lucide-react'

/** VentourKid Ops — tokens aligned with ui-ux-pro-max design system (professional blue, scannable ops UI). */
export const OP_PLAN_UI = {
  surface: 'rounded-xl border border-slate-200 bg-white shadow-sm',
  surfaceMuted: 'rounded-xl border border-slate-200 bg-slate-50/80',
  label: 'text-[11px] font-semibold uppercase tracking-wide text-slate-500',
  focusRing: 'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-blue-600/30 focus-visible:ring-offset-2',
}

export const WORKFLOW_STEPS = [
  { key: 'PLANNING', label: 'Lên kế hoạch' },
  { key: 'IN_REVIEW', label: 'Chờ duyệt' },
  { key: 'APPROVED', label: 'Đã duyệt' },
  { key: 'READY', label: 'Sẵn sàng' },
  { key: 'IN_PROGRESS', label: 'Đang diễn ra' },
  { key: 'COMPLETED', label: 'Hoàn tất' },
]

/** Workspace tabs with icons + logical grouping (divider between groups). */
export function buildWorkspaceTabs({ includeInsurance, includeClosing }) {
  const tabs = [
    { id: 'Tổng quan', icon: LayoutDashboard, group: 'start' },
    { id: 'Lịch trình', icon: MapPin, group: 'route' },
    { id: 'Danh sách phân xe', icon: Bus, group: 'route' },
    { id: 'Hướng dẫn viên', icon: UserCog, group: 'people' },
    { id: 'Lưu ý đặc biệt', icon: StickyNote, group: 'people' },
    { id: 'Người đi kèm', icon: Users, group: 'people' },
    { id: 'Chuẩn bị', icon: ClipboardCheck, group: 'launch' },
  ]
  if (includeInsurance) {
    tabs.push({ id: 'Bảo hiểm', icon: Shield, group: 'launch' })
  }
  tabs.push({ id: 'Sẵn sàng', icon: ClipboardCheck, group: 'launch' })
  if (includeClosing) {
    tabs.push({ id: 'Báo cáo sau tour', icon: Flag, group: 'close' })
  }
  return tabs
}

export function tabDividerBefore(tab, prevTab) {
  if (!prevTab) return false
  return tab.group !== prevTab.group
}
