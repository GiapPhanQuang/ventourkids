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

/** VentourKid Ops — professional blue (ui-ux-pro-max: trust blue #2563EB, slate text). */
export const OP_PLAN_UI = {
  surface: 'rounded-xl border border-slate-200 bg-white shadow-sm',
  surfaceMuted: 'rounded-xl border border-slate-200 bg-slate-50/80',
  label: 'text-[11px] font-semibold uppercase tracking-wide text-slate-500',
  focusRing: 'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-blue-600/30 focus-visible:ring-offset-2',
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
 * Segmented operation-plan IA (funnel / progressive disclosure).
 * Phase = job cluster; sections = tools inside that phase.
 */
export function buildWorkspacePhases({ includeInsurance, includeClosing, includeConsent = true, closingLabel = 'Báo cáo sau tour' }) {
  const section = (id, icon, hint) => ({ id, icon, hint })

  const phases = [
    {
      id: 'crew',
      step: 1,
      label: 'Chuẩn bị đoàn',
      shortLabel: 'Đoàn',
      description: 'Danh sách, xếp xe, người đi kèm',
      sections: [
        section('Tiến độ', LayoutDashboard, 'Tổng quan & bước tiếp theo'),
        section('Danh sách', Users, 'Import, đối chiếu, chốt DS'),
        section('Phân xe', Bus, 'Xếp học sinh vào xe'),
        section('Người đi kèm', Users, 'GV / phụ huynh đi kèm'),
        section('Lưu ý đặc biệt', StickyNote, 'Y tế, dị ứng, ghi chú'),
      ],
    },
    {
      id: 'ops',
      step: 2,
      label: 'Lịch & tài nguyên',
      shortLabel: 'Vận hành',
      description: 'Tracker, HDV, lịch trình, checklist',
      sections: [
        section('Tài nguyên', UserCog, 'Tracker GPS & hướng dẫn viên'),
        section('Lịch trình', MapPin, 'Checkpoint, toạ độ, suất ăn'),
        section('Chuẩn bị', ClipboardCheck, 'Checklist việc quan trọng'),
      ],
    },
    {
      id: 'launch',
      step: 3,
      label: 'Duyệt & sẵn sàng',
      shortLabel: 'Sẵn sàng',
      description: 'Khoá kế hoạch, bắt đầu chuyến',
      sections: [
        section('Sẵn sàng', ClipboardCheck, 'Khoá kế hoạch / bắt đầu'),
      ],
    },
  ]

  if (includeConsent) {
    phases[0].sections.push(section('Đồng thuận', MailCheck, 'Consent PH qua link; hết hạn tự từ chối (chặn READY)'))
  }
  if (includeInsurance) {
    phases[1].sections.push(section('Bảo hiểm', Shield, 'Hồ sơ bảo hiểm chuyến'))
  }
  if (includeClosing) {
    phases.push({
      id: 'closing',
      step: 4,
      label: 'Kết thúc & báo cáo',
      shortLabel: 'Kết thúc',
      description: 'Đóng tour, tổng hợp và lưu báo cáo',
      sections: [
        section(
          closingLabel,
          Flag,
          closingLabel === 'Đóng tour' ? 'Checklist kết thúc chuyến' : 'Báo cáo vận hành đã hoàn tất',
        ),
      ],
    })
  }

  const all = phases.flatMap((p) => p.sections)
  return { phases, all }
}

/** Resolve which phase contains a section id. */
export function findPhaseIdForSection(phases, sectionId) {
  const phase = (phases || []).find((p) => p.sections.some((s) => s.id === sectionId))
  return phase?.id || phases?.[0]?.id || 'crew'
}

/** Legacy step-rail shape — maps phases → flat primary/secondary for older callers. */
export function buildWorkspaceSteps(opts) {
  const { phases, all } = buildWorkspacePhases(opts)
  const primary = []
  let step = 1
  for (const phase of phases) {
    for (const s of phase.sections) {
      if (['Người đi kèm', 'Lưu ý đặc biệt', 'Đồng thuận', 'Bảo hiểm', 'Đóng tour', 'Báo cáo sau tour'].includes(s.id)) {
        continue
      }
      primary.push({ ...s, group: 'primary', step: step++ })
    }
  }
  const secondary = all
    .filter((s) => !primary.some((p) => p.id === s.id))
    .map((s) => ({ ...s, group: 'secondary' }))
  return { primary, secondary, all, phases }
}

/** @deprecated Prefer buildWorkspacePhases */
export function buildWorkspaceTabs(opts) {
  return buildWorkspacePhases(opts).all
}

export function tabDividerBefore(tab, prevTab) {
  if (!prevTab) return false
  return tab.group !== prevTab.group
}
