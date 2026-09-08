import { useCallback, useEffect, useState } from 'react'
import {
  CheckCircle2,
  Download,
  RefreshCw,
  XCircle,
  AlertTriangle,
} from 'lucide-react'
import { toast } from 'sonner'

import Button from '../../../shared/components/ui/Button'
import Card from '../../../shared/components/ui/Card'
import { useAuthStore } from '../../auth/store/authStore'
import { hasAnyPermission, PERMISSIONS } from '../../auth/accessControl'
import {
  exportClosingReportDoc,
  completeTourClosing,
  getTourClosingChecklist,
  getTourClosingReadyCheck,
} from '../api/tourClosingApi'
import { getActiveProposal } from '../../booking/api/bookingApi'
import HeadcountSettlementCard from './HeadcountSettlementCard'
import { ActualHeadcountEvidence } from './ActualHeadcountEvidence'
import { CHECKPOINT_KIND_LABELS } from '../constants'
import { OpPlanTableSkeleton } from './OpPlanLoadingSkeleton'
import { OP_PLAN_UI } from './opPlanUi'
import ConfirmDialog from '../../../shared/components/ConfirmDialog'
import {
  INCIDENT_SEVERITY_LABELS,
  INCIDENT_STATUS_LABELS,
  INCIDENT_TYPE_LABELS,
} from '../../incident/types/incident.types'

const GATE_LABELS = {
  finalAttendance: 'Điểm danh cuối',
  handover: 'Bàn giao học sinh',
  incidents: 'Sự cố đã chốt',
}

function GateRow({ code, ok, subtitle }) {
  return (
    <div className="flex items-center justify-between rounded-lg border border-slate-200 px-3 py-2 text-sm">
      <div>
        <span className="font-medium text-slate-800">{GATE_LABELS[code] || code}</span>
        {subtitle ? <p className="mt-0.5 text-xs text-slate-500">{subtitle}</p> : null}
      </div>
      {ok ? (
        <span className="inline-flex items-center gap-1 text-emerald-700">
          <CheckCircle2 size={16} /> OK
        </span>
      ) : (
        <span className="inline-flex items-center gap-1 text-amber-700">
          <XCircle size={16} /> Chưa đạt
        </span>
      )}
    </div>
  )
}

function dash(value) {
  if (value == null || value === '') return '—'
  return String(value)
}

function formatDateTime(value) {
  if (!value) return '—'
  const d = new Date(value)
  if (Number.isNaN(d.getTime())) return String(value)
  return d.toLocaleString('vi-VN', {
    timeZone: 'Asia/Ho_Chi_Minh',
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  })
}

function formatDate(value) {
  if (!value) return '—'
  if (/^\d{4}-\d{2}-\d{2}$/.test(String(value))) {
    const [y, m, d] = String(value).split('-')
    return `${d}/${m}/${y}`
  }
  return formatDateTime(value)
}

function gateLabel(gate) {
  return gate?.ok ? 'OK' : 'Chưa đạt'
}

function checkpointKindLabel(kind) {
  if (!kind) return '—'
  return CHECKPOINT_KIND_LABELS[kind] || String(kind)
}

function incidentTypeLabel(value) {
  if (!value) return '—'
  return INCIDENT_TYPE_LABELS[value] || String(value)
}

function incidentSeverityLabel(value) {
  if (!value) return '—'
  return INCIDENT_SEVERITY_LABELS[value] || String(value)
}

function incidentStatusLabel(value) {
  if (!value) return '—'
  return INCIDENT_STATUS_LABELS[value] || String(value)
}

function headcountVehicleLabel(row) {
  return (
    row?.vehicleLabel ||
    row?.externalLabel ||
    row?.plateNumber ||
    row?.vehicleType ||
    row?.operationVehicleId ||
    '—'
  )
}

function incidentStudentsLabel(inc) {
  if (Array.isArray(inc?.affectedStudentNames) && inc.affectedStudentNames.length > 0) {
    return inc.affectedStudentNames.filter(Boolean).join(', ')
  }
  if (inc?.affectedStudentsLabel) return String(inc.affectedStudentsLabel)
  return '—'
}

function formatMoney(value) {
  if (value == null || value === '') return '—'
  const n = Number(value)
  if (Number.isNaN(n)) return String(value)
  return `${n.toLocaleString('vi-VN')} đ`
}

function InfoTable({ rows }) {
  return (
    <table className="w-full border-collapse text-sm">
      <tbody>
        {rows.map(([label, value]) => (
          <tr key={label} className="border border-slate-200">
            <th className="w-[34%] bg-slate-50 px-3 py-2 text-left font-medium text-slate-700">
              {label}
            </th>
            <td className="px-3 py-2 text-slate-800">{value}</td>
          </tr>
        ))}
      </tbody>
    </table>
  )
}

/** Readable report layout mirroring the Word export sections. */
export function ClosingReportView({ snapshot, fallbackStudentCount, fallbackTotalAmount, plan }) {
  if (!snapshot) return null

  const tour = snapshot.tour || {}
  const checkpoints = Array.isArray(snapshot.checkpoints) ? snapshot.checkpoints : []
  const incidents = Array.isArray(snapshot.incidentsDetail) ? snapshot.incidentsDetail : []
  const handover = snapshot.handover || {}
  const finalAttendance = snapshot.finalAttendance || {}
  const incidentsGate = snapshot.incidents || {}

  const studentCount =
    tour.studentCount != null && Number(tour.studentCount) > 0
      ? tour.studentCount
      : fallbackStudentCount != null && Number(fallbackStudentCount) > 0
        ? fallbackStudentCount
        : tour.studentCount ?? fallbackStudentCount
  const totalAmount =
    tour.totalAmount != null && Number(tour.totalAmount) > 0
      ? tour.totalAmount
      : tour.totalAmountDisplay != null && Number(tour.totalAmountDisplay) > 0
        ? tour.totalAmountDisplay
        : fallbackTotalAmount != null && Number(fallbackTotalAmount) > 0
          ? fallbackTotalAmount
          : tour.totalAmount ?? tour.totalAmountDisplay ?? fallbackTotalAmount

  const schoolRep = [
    dash(tour.schoolRepName),
    tour.schoolRepTitle ? `(${tour.schoolRepTitle})` : null,
    tour.schoolRepPhone ? `· ${tour.schoolRepPhone}` : null,
  ]
    .filter(Boolean)
    .join(' ')

  return (
    <div className="space-y-5 rounded-lg border border-slate-200 bg-white p-4 text-slate-800">
      <div className="text-center">
        <h3 className="text-base font-bold tracking-wide text-slate-900">
          BÁO CÁO VẬN HÀNH SAU TOUR
        </h3>
        <p className="text-xs italic text-slate-500">VentourKids</p>
      </div>

      <section>
        <h4 className="mb-2 text-sm font-semibold text-slate-900">1. Thông tin tour</h4>
        <InfoTable
          rows={[
            ['Trường', dash(tour.schoolName)],
            ['Người đại diện trường', schoolRep || '—'],
            ['Email đại diện', dash(tour.schoolRepEmail)],
            ['Gói tour', dash(tour.tourPackageName)],
            ['Ngày kế hoạch', formatDate(tour.plannedDate)],
            ['Tổng số học sinh', dash(studentCount)],
            ['Số giáo viên', dash(tour.teacherCount)],
            ['Số phụ huynh', dash(tour.parentCount)],
            ['Tổng tiền tour', formatMoney(totalAmount)],
            [
              'Nguồn sĩ số tính tiền',
              tour.billingSource === 'ACTUAL_HEADCOUNT' ? 'Sĩ số thực tế HDV gửi' : 'Dự kiến / danh sách',
            ],
            ['Mã operation plan', dash(tour.operationPlanId || snapshot.operationPlanId)],
            ['Thời điểm sinh báo cáo', formatDateTime(snapshot.generatedAt)],
          ]}
        />
      </section>

      {Array.isArray(tour.actualHeadcounts) && tour.actualHeadcounts.length > 0 ? (
        <section>
          <h4 className="mb-2 text-sm font-semibold text-slate-900">Sĩ số thực tế theo xe</h4>
          <div className="overflow-x-auto">
            <table className="w-full min-w-[480px] border-collapse text-sm">
              <thead>
                <tr className="bg-slate-50 text-left text-slate-700">
                  <th className="border border-slate-200 px-2 py-2">Xe</th>
                  <th className="border border-slate-200 px-2 py-2">HS</th>
                  <th className="border border-slate-200 px-2 py-2">GV</th>
                  <th className="border border-slate-200 px-2 py-2">PH</th>
                  <th className="border border-slate-200 px-2 py-2">Tổng</th>
                </tr>
              </thead>
              <tbody>
                {tour.actualHeadcounts.map((row) => (
                  <tr key={row.operationVehicleId || `${row.submittedAt}-${row.studentCount}`}>
                    <td className="border border-slate-200 px-2 py-2">
                      {dash(headcountVehicleLabel(row))}
                    </td>
                    <td className="border border-slate-200 px-2 py-2">{dash(row.studentCount)}</td>
                    <td className="border border-slate-200 px-2 py-2">{dash(row.teacherCount)}</td>
                    <td className="border border-slate-200 px-2 py-2">{dash(row.parentCount)}</td>
                    <td className="border border-slate-200 px-2 py-2">{dash(row.totalCount)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </section>
      ) : null}

      <ActualHeadcountEvidence
        plan={plan}
        extraRows={tour.actualHeadcounts}
        hideWhenEmpty
      />

      <section>
        <h4 className="mb-2 text-sm font-semibold text-slate-900">
          2. Checkpoint & thời gian xác nhận
        </h4>
        <div className="overflow-x-auto">
          <table className="w-full min-w-[640px] border-collapse text-sm">
            <thead>
              <tr className="bg-slate-50 text-left text-slate-700">
                <th className="border border-slate-200 px-2 py-2">#</th>
                <th className="border border-slate-200 px-2 py-2">Tên mốc</th>
                <th className="border border-slate-200 px-2 py-2">Loại</th>
                <th className="border border-slate-200 px-2 py-2">Giờ kế hoạch</th>
                <th className="border border-slate-200 px-2 py-2">Xác nhận</th>
                <th className="border border-slate-200 px-2 py-2">Số xe</th>
              </tr>
            </thead>
            <tbody>
              {checkpoints.length === 0 ? (
                <tr>
                  <td colSpan={6} className="border border-slate-200 px-3 py-3 text-slate-500">
                    Chưa có dữ liệu checkpoint.
                  </td>
                </tr>
              ) : (
                checkpoints.map((cp, idx) => (
                  <tr key={cp.id || idx}>
                    <td className="border border-slate-200 px-2 py-2">{idx + 1}</td>
                    <td className="border border-slate-200 px-2 py-2">{dash(cp.name)}</td>
                    <td className="border border-slate-200 px-2 py-2">
                      {checkpointKindLabel(cp.kind)}
                    </td>
                    <td className="border border-slate-200 px-2 py-2">
                      {formatDateTime(cp.plannedStart)}
                    </td>
                    <td className="border border-slate-200 px-2 py-2">
                      {formatDateTime(cp.confirmedAt)}
                    </td>
                    <td className="border border-slate-200 px-2 py-2">
                      {dash(cp.vehiclesConfirmed)}
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </section>

      <section>
        <h4 className="mb-2 text-sm font-semibold text-slate-900">3. Checklist đóng tour</h4>
        <InfoTable
          rows={[
            [
              'Điểm danh cuối (toàn tour)',
              `${gateLabel(finalAttendance)}${
                finalAttendance.expected != null
                  ? ` · ${dash(finalAttendance.present)}/${dash(finalAttendance.expected)} học sinh có mặt`
                  : ''
              }`,
            ],
            [
              'Bàn giao học sinh',
              `${gateLabel(handover)} · ${dash(handover.confirmedCount)}/${dash(handover.vehicleCount)} xe`,
            ],
            [
              'Sự cố đã chốt',
              `${gateLabel(incidentsGate)} · mở: ${dash(incidentsGate.openCount)}`,
            ],
            ['Số phiên điểm danh', dash(snapshot.attendanceSessionCount)],
          ]}
        />
      </section>

      <section>
        <h4 className="mb-2 text-sm font-semibold text-slate-900">4. Sự cố</h4>
        {incidents.length === 0 ? (
          <p className="text-sm text-slate-600">Không có sự cố ghi nhận trên tour này.</p>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full min-w-[860px] border-collapse text-sm">
              <thead>
                <tr className="bg-slate-50 text-left text-slate-700">
                  <th className="border border-slate-200 px-2 py-2">Tiêu đề</th>
                  <th className="border border-slate-200 px-2 py-2">Loại</th>
                  <th className="border border-slate-200 px-2 py-2">Mức độ</th>
                  <th className="border border-slate-200 px-2 py-2">Trạng thái</th>
                  <th className="border border-slate-200 px-2 py-2">HS liên quan</th>
                  <th className="border border-slate-200 px-2 py-2">Vị trí</th>
                  <th className="border border-slate-200 px-2 py-2">Chi tiết</th>
                  <th className="border border-slate-200 px-2 py-2">Thời điểm</th>
                </tr>
              </thead>
              <tbody>
                {incidents.map((inc, idx) => (
                  <tr key={inc.id || idx}>
                    <td className="border border-slate-200 px-2 py-2">{dash(inc.title)}</td>
                    <td className="border border-slate-200 px-2 py-2">
                      {incidentTypeLabel(inc.type || inc.typeLabel)}
                    </td>
                    <td className="border border-slate-200 px-2 py-2">
                      {incidentSeverityLabel(inc.severity || inc.severityLabel)}
                    </td>
                    <td className="border border-slate-200 px-2 py-2">
                      {incidentStatusLabel(inc.status || inc.statusLabel)}
                    </td>
                    <td className="border border-slate-200 px-2 py-2">
                      {dash(incidentStudentsLabel(inc))}
                    </td>
                    <td className="border border-slate-200 px-2 py-2">
                      {dash(inc.locationText || inc.location)}
                    </td>
                    <td className="border border-slate-200 px-2 py-2">
                      {dash(inc.description)}
                    </td>
                    <td className="border border-slate-200 px-2 py-2">
                      {formatDateTime(inc.occurredAt)}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>

      <p className="text-xs italic text-slate-500">
        Báo cáo được sinh tự động sau khi checklist đóng tour đạt đủ điều kiện.
      </p>
    </div>
  )
}

/**
 * WF5 Phase D — checklist status + post-tour report view / Word download.
 * Complete tour and report snapshot are automatic when hard gates are OK.
 */
function ClosingTab({ plan, booking, studentTotalActive, reload }) {
  const user = useAuthStore((s) => s.user)
  const canManage = hasAnyPermission(user, [
    PERMISSIONS.OPERATIONPLAN_MANAGE,
    PERMISSIONS.OPERATIONPLAN_APPROVE,
    PERMISSIONS.OPERATIONPLAN_VIEW,
  ])

  const [checklist, setChecklist] = useState(null)
  const [ready, setReady] = useState(null)
  const [loading, setLoading] = useState(true)
  const [busy, setBusy] = useState(false)
  const [completeDialogOpen, setCompleteDialogOpen] = useState(false)
  const [proposal, setProposal] = useState(null)

  const fallbackStudentCount =
    studentTotalActive ||
    proposal?.numberOfStudents ||
    booking?.expectedStudentCount ||
    plan?.expectedStudentCount ||
    null

  const fallbackPrice = Number(
    proposal?.pricePerStudent ??
      booking?.acceptedVersion?.pricePerStudent ??
      booking?.currentVersion?.pricePerStudent ??
      booking?.pricePerStudent ??
      0,
  )
  const fallbackPriceTeacher = Number(
    proposal?.pricePerTeacher ??
      booking?.acceptedVersion?.pricePerTeacher ??
      booking?.currentVersion?.pricePerTeacher ??
      0,
  )
  const fallbackPriceParent = Number(
    proposal?.pricePerParent ??
      booking?.acceptedVersion?.pricePerParent ??
      booking?.currentVersion?.pricePerParent ??
      0,
  )
  const fallbackStudentsForMoney = Number(
    proposal?.numberOfStudents ??
      booking?.acceptedVersion?.numberOfStudents ??
      booking?.currentVersion?.numberOfStudents ??
      booking?.expectedStudentCount ??
      plan?.expectedStudentCount ??
      studentTotalActive ??
      0,
  )
  const fallbackTeachersForMoney = Number(
    proposal?.numberOfTeachers ??
      booking?.acceptedVersion?.numberOfTeachers ??
      booking?.currentVersion?.numberOfTeachers ??
      0,
  )
  const fallbackParentsForMoney = Number(
    proposal?.numberOfParents ??
      booking?.acceptedVersion?.numberOfParents ??
      booking?.currentVersion?.numberOfParents ??
      0,
  )
  const fallbackTotalAmount =
    fallbackPrice * fallbackStudentsForMoney
    + fallbackPriceTeacher * fallbackTeachersForMoney
    + fallbackPriceParent * fallbackParentsForMoney || null

  const load = useCallback(async () => {
    try {
      const bookingId = booking?.id || plan?.bookingId
      const [c, r, p] = await Promise.all([
        getTourClosingChecklist(plan.id),
        getTourClosingReadyCheck(plan.id).catch(() => null),
        bookingId ? getActiveProposal(bookingId).catch(() => null) : Promise.resolve(null),
      ])
      setChecklist(c)
      setReady(r)
      setProposal(p)
    } catch (error) {
      toast.error(error?.message || 'Không tải được checklist đóng tour.')
      setChecklist(null)
      setReady(null)
    }
  }, [plan, booking])

  useEffect(() => {
    setLoading(true)
    load().finally(() => setLoading(false))
  }, [load])

  const run = async (fn, successMsg) => {
    setBusy(true)
    try {
      await fn()
      if (successMsg) toast.success(successMsg)
      await load()
      reload?.()
    } catch (error) {
      toast.error(error?.message || 'Thao tác thất bại.')
      await load()
    } finally {
      setBusy(false)
    }
  }

  if (loading || !checklist) {
    return <OpPlanTableSkeleton rows={6} />
  }

  const hardGates = ready?.hardGates || {
    finalAttendance: checklist.gates?.finalAttendance?.ok,
    handover: checklist.gates?.handover?.ok,
    incidents: checklist.gates?.incidents?.ok,
  }
  const isReady = ready?.ready ?? Object.values(hardGates).every(Boolean)
  const isCompleted = plan.status === 'COMPLETED' || checklist.status === 'COMPLETED'
  const vehicles = checklist.gates?.handover?.byVehicle || []
  const feedbacks = checklist.feedbacks || []
  const confirmedVehicles = vehicles.filter((v) => v.confirmedSource === 'DROPOFF').length
  const displayGates = [
    {
      code: 'finalAttendance',
      ok: Boolean(hardGates.finalAttendance),
      subtitle: 'Xác nhận điểm danh cuối cho toàn bộ học sinh',
    },
    {
      code: 'handover',
      ok: Boolean(hardGates.handover),
      subtitle: vehicles.length
        ? `Tự xanh khi mọi Guide xong DROPOFF · ${confirmedVehicles}/${vehicles.length} xe DROPOFF`
        : 'Tự xanh khi mọi Guide hoàn thành DROPOFF + điểm danh xe mình',
    },

    { code: 'incidents', ok: Boolean(hardGates.incidents) },
  ]

  const handleComplete = async () => {
    setCompleteDialogOpen(false)
    await run(
      () => completeTourClosing(plan.id, { reason: 'Đóng tour từ checklist kết thúc chuyến' }),
      'Đã hoàn tất chuyến.',
    )
  }

  return (
    <div className="space-y-4">
      <Card className={`${OP_PLAN_UI.surface} p-4`}>
        <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
          <div>
            <h3 className="text-sm font-semibold text-slate-900">Checklist đóng tour</h3>
            <p className="text-xs text-slate-500">
              Trạng thái checklist: <strong>{checklist.status}</strong>
              {ready ? ` · Ready: ${isReady ? 'Có' : 'Chưa'}` : null}
            </p>
          </div>
          <Button
            size="sm"
            variant="outline"
            icon={<RefreshCw size={14} />}
            disabled={busy}
            onClick={() => run(load)}
          >
            Làm mới
          </Button>
        </div>

        <div className="grid gap-2 sm:grid-cols-2">
          {displayGates.map((g) => (
            <GateRow key={g.code} code={g.code} ok={g.ok} subtitle={g.subtitle} />
          ))}
        </div>

        {!isCompleted ? (
          <div className="mt-3 flex flex-wrap items-center justify-between gap-3 rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-xs text-amber-900">
            <div className="flex items-start gap-2">
              <AlertTriangle size={14} className="mt-0.5 shrink-0" />
              <span>
                Hoàn tất 4 điều kiện bắt buộc trước khi đóng tour. Báo cáo sau tour sẽ được tạo sau khi chuyến hoàn tất.
              </span>
            </div>
            <Button
              size="sm"
              icon={<CheckCircle2 size={14} />}
              disabled={busy || !isReady}
              onClick={() => setCompleteDialogOpen(true)}
            >
              Hoàn tất chuyến
            </Button>
          </div>
        ) : (
          <div className="mt-3 rounded-lg border border-emerald-200 bg-emerald-50 px-3 py-2 text-xs text-emerald-900">
            Tour đã hoàn tất (COMPLETED) — checklist đóng tour đã khóa.
          </div>
        )}
      </Card>

      <HeadcountSettlementCard planId={plan.id} plan={plan} />

      {isCompleted && canManage ? (
        <Card className={`${OP_PLAN_UI.surface} space-y-3 p-4`}>
          <div className="flex flex-wrap items-start justify-between gap-2">
            <div>
              <h4 className="text-sm font-semibold text-slate-900">Báo cáo vận hành</h4>
              <p className="text-xs text-slate-500">
                Hiển thị giống bản Word — có thể tải file để in/lưu trữ.
              </p>
            </div>
            <Button
              size="sm"
              icon={<Download size={14} />}
              disabled={busy || !checklist.reportSnapshot}
              onClick={async () => {
                setBusy(true)
                try {
                  await exportClosingReportDoc(plan.id)
                  toast.success('Đã tải file Word báo cáo')
                } catch (error) {
                  toast.error(error?.message || 'Không tải được file Word')
                } finally {
                  setBusy(false)
                }
              }}
            >
              Tải Word
            </Button>
          </div>

          {checklist.reportSnapshot ? (
            <ClosingReportView
              snapshot={checklist.reportSnapshot}
              fallbackStudentCount={fallbackStudentCount}
              fallbackTotalAmount={fallbackTotalAmount}
              plan={plan}
            />
          ) : (
            <p className="text-xs text-slate-500">
              Chưa có báo cáo — làm mới trang sau khi tour tự Complete (snapshot sinh tự động).
            </p>
          )}
        </Card>
      ) : null}

      <Card className={`${OP_PLAN_UI.surface} p-4`}>
        <h4 className="mb-2 text-sm font-semibold">Feedback đã nhận</h4>
        {feedbacks.length > 0 ? (
          <ul className="space-y-2 text-sm">
            {feedbacks.map((f) => (
              <li key={f.id || `${f.actorRole}-${f.submittedAt}`} className="rounded-lg border border-slate-200 px-3 py-2">
                <div className="font-medium">
                  {f.actorRole === 'SCHOOL_REPRESENTATIVE'
                    ? 'Đại diện trường'
                    : f.actorRole === 'PARENT'
                      ? 'Phụ huynh'
                      : f.actorRole}{' '}
                  · {f.rating}/5
                </div>
                <div className="text-xs text-slate-600">{f.comment || '—'}</div>
                {f.submittedAt ? (
                  <div className="mt-1 text-[11px] text-slate-400">
                    {new Date(f.submittedAt).toLocaleString('vi-VN')}
                  </div>
                ) : null}
              </li>
            ))}
          </ul>
        ) : (
          <p className="text-xs text-slate-500">
            Chưa có feedback từ đại diện trường / phụ huynh.
          </p>
        )}
      </Card>
      <ConfirmDialog
        open={completeDialogOpen}
        title="Hoàn tất chuyến?"
        description="Bạn sắp đóng tour. Hệ thống sẽ kiểm tra lại điểm danh cuối, bàn giao học sinh, và các sự cố trước khi hoàn tất. Báo cáo sau tour sẽ được tạo sau đó."
        confirmText="Hoàn tất chuyến"
        cancelText="Quay lại"
        onClose={() => setCompleteDialogOpen(false)}
        onConfirm={handleComplete}
      />
    </div>
  )
}

export default ClosingTab
