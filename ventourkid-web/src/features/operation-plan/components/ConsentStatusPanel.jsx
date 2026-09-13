import { useCallback, useEffect, useMemo, useState } from 'react'
import { CheckCircle2, Clock3, Mail, MailCheck, MessageSquareText, Search, Send, XCircle } from 'lucide-react'
import { toast } from 'sonner'

import Button from '../../../shared/components/ui/Button'
import Card from '../../../shared/components/ui/Card'
import { defaultConsentDeadlineLocal } from '../../consent/consentDeadlineUtils'
import { dispatchConsentPackage, getConsentStatuses, getSchoolConsentStatuses } from '../../consent/api/consentApi'
import FaceConsentLegalNotice from '../../consent/components/FaceConsentLegalNotice'
import {
  DEFAULT_CONSENT_NOTICE_TEXT,
  DEFAULT_MANDATORY_TOUR_TERMS,
  DEFAULT_SCOPE_DESCRIPTIONS,
} from '../../consent/faceConsentNotice'

const STATUS = {
  PENDING: ['Chưa phản hồi', Clock3, 'bg-amber-50 text-amber-800'],
  CONFIRMED: ['Đã xác nhận', CheckCircle2, 'bg-emerald-50 text-emerald-800'],
  DECLINED: ['Từ chối khuôn mặt', XCircle, 'bg-rose-50 text-rose-800'],
}
const DELIVERY_LABEL = {
  QUEUED: 'Đang gửi link…',
  SENT: 'Đã gửi link',
  FAILED: 'Gửi link thất bại',
}
const formatChannels = (value) => {
  if (!value) return ''
  try { return JSON.parse(value).join(', ') } catch { return value }
}
const parseFaceEnrollmentReminders = (value) => value
  .split(',')
  .map((item) => item.trim().match(/^(?:D-)?(\d+)\s+((?:[01]\d|2[0-3]):[0-5]\d)$/i))
  .filter(Boolean)
  .map((match) => ({ daysBefore: Number(match[1]), time: match[2] }))
  .filter((item) => Number.isInteger(item.daysBefore) && item.daysBefore > 0)

export default function ConsentStatusPanel({
  plan,
  canDispatch = false,
  schoolView = false,
  onDispatched,
}) {
  const [rows, setRows] = useState([])
  const [loading, setLoading] = useState(true)
  const [showForm, setShowForm] = useState(false)
  const [sending, setSending] = useState(false)
  const [pollUntil, setPollUntil] = useState(0)
  const [selectedIds, setSelectedIds] = useState(() => new Set())
  const [recipientQuery, setRecipientQuery] = useState('')
  const [form, setForm] = useState(() => ({
    version: `trip-consent-${plan.plannedDate || 'v1'}`,
    title: 'Đồng thuận dữ liệu chuyến đi',
    noticeText: DEFAULT_CONSENT_NOTICE_TEXT,
    deadlineAt: defaultConsentDeadlineLocal(plan.plannedDate),
    faceEnrollmentRemindersText: 'D-7 08:00, D-3 08:00',
  }))
  const selectedReminders = useMemo(
    () => parseFaceEnrollmentReminders(form.faceEnrollmentRemindersText),
    [form.faceEnrollmentRemindersText],
  )

  const openConsentForm = () => {
    setForm((current) => ({
      ...current,
      version: `trip-consent-${plan.plannedDate || 'v1'}`,
      deadlineAt: current.deadlineAt || defaultConsentDeadlineLocal(plan.plannedDate),
    }))
    setShowForm(true)
  }
  const load = useCallback((silent = false) => {
    if (!silent) setLoading(true)
    const loader = schoolView ? getSchoolConsentStatuses : getConsentStatuses
    loader(plan.id)
      .then((items) => setRows(Array.isArray(items) ? items : []))
      .catch((error) => {
        if (!silent) {
          setRows([])
          toast.error(error?.message || 'Không tải được thống kê đồng thuận phụ huynh.')
        }
      })
      .finally(() => {
        if (!silent) setLoading(false)
      })
  }, [plan.id, schoolView])
  useEffect(load, [load])
  useEffect(() => {
    const queued = rows.some((row) => row.deliveryStatus === 'QUEUED')
    if (!queued && Date.now() > pollUntil) return undefined
    const timer = window.setTimeout(() => load(true), 2000)
    return () => window.clearTimeout(timer)
  }, [rows, load, pollUntil])
  useEffect(() => {
    if (!rows.some((row) => row.status === 'PENDING')) return undefined
    const timer = window.setInterval(() => load(true), 30_000)
    return () => window.clearInterval(timer)
  }, [rows, load])

  const dispatch = async () => {
    if (selectedIds.size === 0) {
      toast.warning('Hãy chọn ít nhất một học sinh để gửi gói consent.')
      return
    }
    if (!form.deadlineAt) {
      toast.warning('Hãy chọn hạn phản hồi trước mốc nhắc đăng ký khuôn mặt sớm nhất.')
      return
    }
    const faceEnrollmentReminders = selectedReminders
    if (faceEnrollmentReminders.length === 0 || new Set(faceEnrollmentReminders.map((item) => item.daysBefore)).size !== faceEnrollmentReminders.length) {
      toast.error('Nhập các mốc nhắc khuôn mặt dạng D-N, cách nhau bằng dấu phẩy; ví dụ: 5, 2.')
      return
    }
    if (new Date(form.deadlineAt) <= new Date()) {
      toast.error('Hạn phản hồi phải ở tương lai.')
      return
    }
    setSending(true)
    try {
      const consentForm = Object.fromEntries(
        Object.entries(form).filter(([key]) => key !== 'faceEnrollmentRemindersText'),
      )
      const result = await dispatchConsentPackage(plan.id, {
        ...consentForm,
        deadlineAt: form.deadlineAt ? new Date(form.deadlineAt).toISOString() : null,
        scopeDescriptions: DEFAULT_SCOPE_DESCRIPTIONS,
        mandatoryTourTerms: DEFAULT_MANDATORY_TOUR_TERMS,
        faceEnrollmentReminders,
        rosterStudentIds: [...selectedIds],
      })
      const skipped = result.skippedAlreadyConfirmed || 0
      const skippedNote = skipped > 0 ? ` (bỏ qua ${skipped} học sinh đã xác nhận)` : ''
      toast.success(`Đã xếp hàng gửi ${result.queued || 0}/${result.totalStudents || 0} link đồng thuận${skippedNote}. Email/SMS đang được xử lý nền.`)
      setShowForm(false); setSelectedIds(new Set()); setRecipientQuery(''); setPollUntil(Date.now() + 60_000); load()
      onDispatched?.()
    } catch (error) { toast.error(error?.message || 'Không thể gửi gói đồng thuận.') }
    finally { setSending(false) }
  }

  const toggleRecipient = (id) => setSelectedIds((current) => {
    const next = new Set(current)
    if (next.has(id)) next.delete(id); else next.add(id)
    return next
  })
  const normalizedQuery = recipientQuery.trim().toLocaleLowerCase('vi')
  const filteredRecipients = normalizedQuery
    ? rows.filter((row) => `${row.studentName} ${row.className}`.toLocaleLowerCase('vi').includes(normalizedQuery))
    : rows
  const allFilteredSelected = filteredRecipients.length > 0 && filteredRecipients.every((row) => selectedIds.has(row.rosterStudentId))
  const toggleAllFiltered = () => setSelectedIds((current) => {
    const next = new Set(current)
    if (allFilteredSelected) filteredRecipients.forEach((row) => next.delete(row.rosterStudentId))
    else filteredRecipients.forEach((row) => next.add(row.rosterStudentId))
    return next
  })

  const totals = rows.reduce((acc, row) => ({ ...acc, [row.status]: (acc[row.status] || 0) + 1 }), {})
  return (
    <Card className="mb-5">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <p className="flex items-center gap-2 font-semibold text-slate-900">
            <MailCheck size={18} className="text-teal-700" />
            Thu thập đồng thuận phụ huynh
          </p>
          <p className="mt-1 text-xs text-slate-500">
            GPS điện thoại HDV và media là điều khoản chuyến bắt buộc (không định vị từng học sinh). Điểm danh khuôn mặt chỉ do phụ huynh phản hồi qua link;
            hết hạn mà chưa trả lời thì hệ thống tự ghi nhận từ chối khuôn mặt.
          </p>
        </div>
        <div className="flex flex-wrap gap-2">
          {canDispatch && plan.rosterLockedAt ? (
            <Button size="sm" icon={<Send size={14} />} onClick={() => (showForm ? setShowForm(false) : openConsentForm())}>
              Tạo và gửi gói consent
            </Button>
          ) : null}
        </div>
      </div>
      <div className="mt-4 flex flex-wrap items-center gap-2 text-xs">
        <span className="rounded-full bg-amber-50 px-3 py-1 text-amber-800">Chưa phản hồi: {totals.PENDING || 0}</span>
        <span className="rounded-full bg-emerald-50 px-3 py-1 text-emerald-800">Đã xác nhận: {totals.CONFIRMED || 0}</span>
        <span className="rounded-full bg-rose-50 px-3 py-1 text-rose-800">Từ chối khuôn mặt: {totals.DECLINED || 0}</span>
      </div>
      {showForm && (
        <div className="mt-4 grid gap-3 rounded-xl border border-slate-200 bg-slate-50 p-4 sm:grid-cols-2">
          <label className="text-xs font-medium text-slate-700">Phiên bản<input className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2" value={form.version} onChange={(e) => setForm((f) => ({ ...f, version: e.target.value }))} /></label>
          <label className="text-xs font-medium text-slate-700">
            Hạn phản hồi
            <input
              type="datetime-local"
              className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2"
              value={form.deadlineAt}
              onChange={(e) => setForm((f) => ({ ...f, deadlineAt: e.target.value }))}
            />
          </label>
          <label className="text-xs font-medium text-slate-700">
            Nhắc đăng ký khuôn mặt
            <input
              className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2"
              value={form.faceEnrollmentRemindersText}
              onChange={(e) => setForm((f) => ({ ...f, faceEnrollmentRemindersText: e.target.value }))}
              title="Nhập D-7 08:00, D-3 15:30"
              placeholder="Ví dụ: 5, 2"
            />
            <span className="mt-1 block text-[11px] font-normal text-slate-500">Nhập các mốc D-N, cách nhau bằng dấu phẩy. Ví dụ 5, 2 sẽ nhắc lúc 08:00 ngày D-5 và D-2.</span>
          </label>
          <label className="text-xs font-medium text-slate-700 sm:col-span-2">Tiêu đề<input className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2" value={form.title} onChange={(e) => setForm((f) => ({ ...f, title: e.target.value }))} /></label>
          <label className="text-xs font-medium text-slate-700 sm:col-span-2">Nội dung thông báo<textarea rows={3} className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2" value={form.noticeText} onChange={(e) => setForm((f) => ({ ...f, noticeText: e.target.value }))} /></label>
          <div className="sm:col-span-2 rounded-xl border border-slate-200 bg-white p-3">
            <p className="text-xs font-semibold text-slate-800">Thông báo đồng thuận khuôn mặt gửi phụ huynh</p>
            <p className="mt-1 text-[11px] text-slate-500">Nội dung pháp lý cố định theo Luật 91/2025/QH15 và Nghị định 356/2025/NĐ-CP. Phụ huynh phải đọc và cam kết khi chọn đồng ý.</p>
            <div className="mt-2">
              <FaceConsentLegalNotice />
            </div>
          </div>
          <fieldset className="sm:col-span-2 overflow-hidden rounded-xl border border-slate-200 bg-white">
            <legend className="sr-only">Chọn học sinh nhận gói consent</legend>
            <div className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-200 px-3 py-2.5">
              <div>
                <p className="text-xs font-semibold text-slate-800">Người nhận</p>
                <p className="text-[11px] text-slate-500">Đã chọn {selectedIds.size}/{rows.length} học sinh</p>
              </div>
              <label className="flex cursor-pointer items-center gap-2 text-xs font-medium text-teal-700">
                <input type="checkbox" className="h-4 w-4 rounded border-slate-300 accent-teal-700" checked={allFilteredSelected} onChange={toggleAllFiltered} disabled={filteredRecipients.length === 0} />
                Chọn tất cả kết quả
              </label>
            </div>
            <label className="relative block border-b border-slate-100 p-2.5">
              <span className="sr-only">Tìm học sinh theo tên hoặc lớp</span>
              <Search size={15} className="pointer-events-none absolute left-5 top-1/2 -translate-y-1/2 text-slate-400" />
              <input value={recipientQuery} onChange={(e) => setRecipientQuery(e.target.value)} placeholder="Tìm theo tên hoặc lớp…" className="w-full rounded-lg border border-slate-200 py-2 pl-9 pr-3 text-sm outline-none focus:border-teal-500 focus:ring-2 focus:ring-teal-100" />
            </label>
            <div className="max-h-56 overflow-y-auto">
              {filteredRecipients.length === 0 ? (
                <p className="px-3 py-6 text-center text-xs text-slate-500">Không tìm thấy học sinh phù hợp.</p>
              ) : filteredRecipients.map((row) => (
                <label key={row.rosterStudentId} className="flex cursor-pointer items-center gap-3 border-b border-slate-100 px-3 py-2.5 last:border-0 hover:bg-teal-50/50">
                  <input type="checkbox" className="h-4 w-4 shrink-0 rounded border-slate-300 accent-teal-700" checked={selectedIds.has(row.rosterStudentId)} onChange={() => toggleRecipient(row.rosterStudentId)} />
                  <span className="min-w-0 flex-1">
                    <span className="block truncate text-sm font-medium text-slate-800">{row.studentName}</span>
                    <span className="block text-[11px] text-slate-500">{row.className || 'Chưa có lớp'}</span>
                  </span>
                  <span className="flex shrink-0 items-center gap-1.5" title={row.hasParentEmail ? 'Có email phụ huynh' : row.hasParentPhone ? 'Sẽ gửi qua SMS' : 'Thiếu thông tin liên hệ'}>
                    {row.hasParentEmail ? <Mail size={14} className="text-teal-600" /> : row.hasParentPhone ? <MessageSquareText size={14} className="text-amber-600" /> : <XCircle size={14} className="text-rose-500" />}
                  </span>
                </label>
              ))}
            </div>
          </fieldset>
          <div className="flex items-center justify-between gap-3 sm:col-span-2">
            <p className="text-xs text-slate-500">Chỉ những học sinh đã chọn mới được tạo link và gửi.</p>
            <Button onClick={dispatch} disabled={sending || selectedIds.size === 0}>{sending ? 'Đang xếp hàng…' : `Gửi cho ${selectedIds.size} học sinh`}</Button>
          </div>
        </div>
      )}
      <div className="mt-4 max-h-64 overflow-auto rounded-lg border border-slate-100">
        {loading ? (
          <p className="p-4 text-center text-sm text-slate-500">Đang tải trạng thái…</p>
        ) : rows.length === 0 ? (
          <p className="p-4 text-center text-sm text-slate-500">
            Chưa có học sinh ACTIVE trên roster của kế hoạch này, hoặc không tải được trạng thái đồng thuận.
          </p>
        ) : rows.map((row) => {
          const [label, Icon, cls] = STATUS[row.status] || STATUS.PENDING
          const channels = formatChannels(row.deliveryChannels)
          return (
            <div key={`${row.rosterStudentId}-${row.studentName}`} className="flex items-center justify-between gap-3 border-b border-slate-100 px-3 py-2.5 last:border-0">
              <div className="min-w-0">
                <p className="text-sm font-medium text-slate-900">{row.studentName}</p>
                <p className="text-xs text-slate-500">{row.className || 'Chưa có lớp'}</p>
                {row.deliveryStatus ? (
                  <p className={`mt-0.5 text-[11px] ${row.deliveryStatus === 'FAILED' ? 'text-rose-600' : 'text-slate-500'}`}>
                    {DELIVERY_LABEL[row.deliveryStatus] || row.deliveryStatus}
                    {channels ? ` · ${channels}` : ''}
                  </p>
                ) : null}
              </div>
              <span className={`inline-flex shrink-0 items-center gap-1 rounded-full px-2 py-1 text-xs font-medium ${cls}`}>
                <Icon size={12} />
                {label}
              </span>
            </div>
          )
        })}
      </div>
    </Card>
  )
}
