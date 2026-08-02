import { useCallback, useEffect, useState } from 'react'
import { CheckCircle2, Clock3, MailCheck, Send, XCircle } from 'lucide-react'
import { toast } from 'sonner'

import Button from '../../../shared/components/ui/Button'
import Card from '../../../shared/components/ui/Card'
import { dispatchConsentPackage, getConsentStatuses, getSchoolConsentStatuses } from '../../consent/api/consentApi'

const DEFAULT_DESCRIPTIONS = {
  FACE_ATTENDANCE: 'Dùng dữ liệu khuôn mặt để hỗ trợ điểm danh trong chuyến đi.',
  VEHICLE_GPS_TRACKING: 'Hiển thị vị trí xe trong thời gian diễn ra chuyến đi.',
  MEDIA_VISIBILITY: 'Cho phép chụp, lưu và chia sẻ ảnh/video theo phạm vi thông báo.',
  LIVESTREAM_ACCESS: 'Cho phép học sinh xuất hiện trong livestream của chuyến đi.',
}
const STATUS = {
  PENDING: ['Chưa phản hồi', Clock3, 'bg-amber-50 text-amber-800'],
  CONFIRMED: ['Đã xác nhận', CheckCircle2, 'bg-emerald-50 text-emerald-800'],
  DECLINED: ['Có mục từ chối', XCircle, 'bg-rose-50 text-rose-800'],
}

export default function ConsentStatusPanel({ plan, canDispatch = false, schoolView = false }) {
  const [rows, setRows] = useState([])
  const [loading, setLoading] = useState(true)
  const [showForm, setShowForm] = useState(false)
  const [sending, setSending] = useState(false)
  const [form, setForm] = useState({
    version: `trip-consent-${plan.plannedDate || 'v1'}`,
    title: 'Đồng thuận dữ liệu chuyến đi',
    noticeText: 'Vui lòng xem và lựa chọn độc lập cho từng mục đích xử lý dữ liệu dưới đây.',
    deadlineAt: '',
  })
  const load = useCallback(() => {
    setLoading(true)
    const loader = schoolView ? getSchoolConsentStatuses : getConsentStatuses
    loader(plan.id).then((items) => setRows(Array.isArray(items) ? items : [])).catch(() => setRows([])).finally(() => setLoading(false))
  }, [plan.id, schoolView])
  useEffect(load, [load])

  const dispatch = async () => {
    setSending(true)
    try {
      const result = await dispatchConsentPackage(plan.id, { ...form, deadlineAt: form.deadlineAt ? new Date(form.deadlineAt).toISOString() : null, scopeDescriptions: DEFAULT_DESCRIPTIONS })
      toast.success(`Đã gửi ${result.sent || 0} link đồng thuận.`)
      setShowForm(false); load()
    } catch (error) { toast.error(error?.message || 'Không thể gửi gói đồng thuận.') }
    finally { setSending(false) }
  }

  const totals = rows.reduce((acc, row) => ({ ...acc, [row.status]: (acc[row.status] || 0) + 1 }), {})
  return <Card className="mb-5">
    <div className="flex flex-wrap items-start justify-between gap-3">
      <div><p className="flex items-center gap-2 font-semibold text-slate-900"><MailCheck size={18} className="text-teal-700"/>Thu thập đồng thuận phụ huynh</p><p className="mt-1 text-xs text-slate-500">Chỉ hiển thị trạng thái. Ops/nhà trường không thể lựa chọn thay phụ huynh.</p></div>
      {canDispatch && plan.rosterLockedAt && <Button size="sm" icon={<Send size={14}/>} onClick={() => setShowForm((v) => !v)}>Tạo và gửi gói consent</Button>}
    </div>
    <div className="mt-4 flex flex-wrap gap-2 text-xs"><span className="rounded-full bg-amber-50 px-3 py-1 text-amber-800">Chưa phản hồi: {totals.PENDING || 0}</span><span className="rounded-full bg-emerald-50 px-3 py-1 text-emerald-800">Đã xác nhận: {totals.CONFIRMED || 0}</span><span className="rounded-full bg-rose-50 px-3 py-1 text-rose-800">Có mục từ chối: {totals.DECLINED || 0}</span></div>
    {showForm && <div className="mt-4 grid gap-3 rounded-xl border border-slate-200 bg-slate-50 p-4 sm:grid-cols-2">
      <label className="text-xs font-medium text-slate-700">Phiên bản<input className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2" value={form.version} onChange={(e) => setForm((f) => ({...f,version:e.target.value}))}/></label>
      <label className="text-xs font-medium text-slate-700">Hạn phản hồi<input type="datetime-local" className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2" value={form.deadlineAt} onChange={(e) => setForm((f) => ({...f,deadlineAt:e.target.value}))}/></label>
      <label className="text-xs font-medium text-slate-700 sm:col-span-2">Tiêu đề<input className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2" value={form.title} onChange={(e) => setForm((f) => ({...f,title:e.target.value}))}/></label>
      <label className="text-xs font-medium text-slate-700 sm:col-span-2">Nội dung thông báo<textarea rows={3} className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2" value={form.noticeText} onChange={(e) => setForm((f) => ({...f,noticeText:e.target.value}))}/></label>
      <div className="sm:col-span-2"><Button onClick={dispatch} disabled={sending}>{sending ? 'Đang gửi…' : 'Xác nhận tạo gói và gửi link'}</Button></div>
    </div>}
    <div className="mt-4 max-h-64 overflow-auto rounded-lg border border-slate-100">
      {loading ? <p className="p-4 text-center text-sm text-slate-500">Đang tải trạng thái…</p> : rows.map((row) => { const [label, Icon, cls] = STATUS[row.status] || STATUS.PENDING; return <div key={`${row.rosterStudentId}-${row.studentName}`} className="flex items-center justify-between border-b border-slate-100 px-3 py-2.5 last:border-0"><div><p className="text-sm font-medium text-slate-900">{row.studentName}</p><p className="text-xs text-slate-500">{row.className || 'Chưa có lớp'}</p></div><span className={`inline-flex items-center gap-1 rounded-full px-2 py-1 text-xs font-medium ${cls}`}><Icon size={12}/>{label}</span></div> })}
    </div>
  </Card>
}
