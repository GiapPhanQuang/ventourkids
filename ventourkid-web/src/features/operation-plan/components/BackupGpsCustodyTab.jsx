import { useCallback, useEffect, useMemo, useState } from 'react'
import { CheckCircle2, ClipboardCheck, Search, ShieldCheck } from 'lucide-react'
import { toast } from 'sonner'

import Button from '../../../shared/components/ui/Button'
import Card from '../../../shared/components/ui/Card'
import EmptyState from '../../../shared/components/ui/EmptyState'
import InlineSpinner from '../../../shared/components/ui/InlineSpinner'
import { getGuideAssignmentBoard, handOverBackupGpsDevices, listAvailableBackupGpsDevices, listPlanBackupGpsCustody } from '../api/operationPlanApi'

function BackupGpsCustodyTab({ plan, canOperate }) {
  const planId = plan?.id
  const [guides, setGuides] = useState([])
  const [devices, setDevices] = useState([])
  const [custody, setCustody] = useState([])
  const [selectedGuideId, setSelectedGuideId] = useState('')
  const [selectedDeviceIds, setSelectedDeviceIds] = useState(() => new Set())
  const [keyword, setKeyword] = useState('')
  const [loading, setLoading] = useState(true)
  const [submitting, setSubmitting] = useState(false)
  const canHandOver = canOperate && ['READY', 'IN_PROGRESS'].includes(plan.status)

  const load = useCallback(async () => {
    if (!planId) return
    setLoading(true)
    try {
      const [board, available, handedOver] = await Promise.all([getGuideAssignmentBoard(planId), listAvailableBackupGpsDevices(), listPlanBackupGpsCustody(planId)])
      const planGuides = (board?.guidesOnPlan || []).filter((guide) => guide.profileId)
      setGuides(planGuides)
      setDevices(available || [])
      setCustody(handedOver || [])
      setSelectedGuideId((current) => planGuides.some((guide) => guide.profileId === current) ? current : '')
      setSelectedDeviceIds(new Set())
    } catch (error) {
      toast.error(error?.message || 'Không thể tải dữ liệu GPS dự phòng.')
    } finally { setLoading(false) }
  }, [planId])

  useEffect(() => { void load() }, [load])
  const visibleDevices = useMemo(() => {
    const term = keyword.trim().toLowerCase()
    return term ? devices.filter((device) => device.deviceCode?.toLowerCase().includes(term)) : devices
  }, [devices, keyword])
  const toggleDevice = (id) => setSelectedDeviceIds((current) => {
    const next = new Set(current)
    next.has(id) ? next.delete(id) : next.add(id)
    return next
  })
  const handOver = async () => {
    if (!selectedGuideId || selectedDeviceIds.size === 0) return
    setSubmitting(true)
    try {
      await handOverBackupGpsDevices({ operationPlanId: plan.id, tourGuideProfileId: selectedGuideId, deviceIds: [...selectedDeviceIds] })
      toast.success('Đã bàn giao GPS dự phòng cho hướng dẫn viên.')
      await load()
    } catch (error) {
      toast.error(error?.message || 'Bàn giao GPS dự phòng không thành công.')
    } finally { setSubmitting(false) }
  }

  if (loading) return <p className="flex items-center gap-2 text-sm text-neutral-500"><InlineSpinner size={14} />Đang tải GPS dự phòng…</p>
  return <div className="space-y-5">
    <div className="flex flex-wrap items-start justify-between gap-3 rounded-xl border border-sky-100 bg-sky-50/70 p-4">
      <div className="flex gap-3"><span className="mt-0.5 rounded-lg bg-sky-600 p-2 text-white"><ShieldCheck size={18} /></span><div><h3 className="text-sm font-semibold text-slate-900">GPS dự phòng theo hướng dẫn viên</h3><p className="mt-1 max-w-2xl text-xs leading-5 text-slate-600">Chọn HDV đã được thêm vào tour và GPS sẵn sàng. Sau bàn giao, chỉ HDV đó được dùng GPS này để thay thiết bị trong tour.</p></div></div>
      <span className="rounded-full border border-sky-200 bg-white px-2.5 py-1 text-xs font-medium text-sky-800">{devices.length} GPS sẵn sàng</span>
    </div>
    {!canHandOver ? <div className="rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-sm text-amber-900">Chỉ bàn giao khi kế hoạch ở trạng thái Sẵn sàng hoặc Đang thực hiện.</div> : null}
    {guides.length === 0 ? <EmptyState icon={ClipboardCheck} title="Chưa có HDV trong tour" description="Thêm HDV vào tour trước khi bàn giao GPS dự phòng." /> : <div className="grid gap-5 xl:grid-cols-[minmax(0,1.15fr)_minmax(20rem,0.85fr)]">
      <Card className="space-y-4 border-slate-200"><div><p className="text-sm font-semibold text-slate-900">1. Chọn người nhận</p><p className="mt-1 text-xs text-neutral-500">Danh sách lấy trực tiếp từ HDV đã thêm vào tour.</p></div><div className="grid gap-2 sm:grid-cols-2">{guides.map((guide) => { const selected = selectedGuideId === guide.profileId; return <button key={guide.profileId} type="button" disabled={!canHandOver || submitting} onClick={() => setSelectedGuideId(guide.profileId)} className={`rounded-xl border p-3 text-left transition focus:outline-none focus:ring-2 focus:ring-sky-500 disabled:cursor-not-allowed disabled:opacity-60 ${selected ? 'border-sky-500 bg-sky-50 shadow-sm' : 'border-slate-200 bg-white hover:border-sky-300 hover:bg-slate-50'}`}><div className="flex items-start justify-between gap-2"><span className="font-medium text-slate-900">{guide.fullName || guide.phoneMasked}</span>{selected ? <CheckCircle2 size={17} className="shrink-0 text-sky-600" /> : null}</div><p className="mt-1 text-xs text-slate-500">{guide.vehicleLabel || 'HDV của tour'}</p></button> })}</div></Card>
      <Card className="space-y-4 border-slate-200"><div><p className="text-sm font-semibold text-slate-900">2. Chọn GPS dự phòng</p><p className="mt-1 text-xs text-neutral-500">Chỉ hiển thị GPS AVAILABLE, credential ACTIVE và provisioning READY.</p></div><label className="flex items-center gap-2 rounded-lg border border-slate-200 bg-white px-3 py-2 focus-within:ring-2 focus-within:ring-sky-500"><Search size={15} className="text-slate-400" /><input value={keyword} onChange={(event) => setKeyword(event.target.value)} placeholder="Tìm mã GPS..." className="w-full bg-transparent text-sm outline-none" /></label><div className="max-h-64 space-y-1 overflow-y-auto rounded-lg border border-slate-200 p-1.5">{visibleDevices.length === 0 ? <p className="p-3 text-center text-xs text-slate-500">Không có GPS sẵn sàng.</p> : visibleDevices.map((device) => <label key={device.deviceId} className="flex cursor-pointer items-center gap-3 rounded-md px-2.5 py-2 hover:bg-slate-50"><input type="checkbox" checked={selectedDeviceIds.has(device.deviceId)} disabled={!canHandOver || submitting} onChange={() => toggleDevice(device.deviceId)} className="h-4 w-4 rounded border-slate-300 text-sky-600 focus:ring-sky-500" /><span className="min-w-0 flex-1 text-sm font-medium text-slate-800">{device.deviceCode}</span><span className="text-xs text-slate-500">{device.batteryLevel == null ? '—' : `${device.batteryLevel}%`}</span></label>)}</div><Button className="w-full justify-center" disabled={!canHandOver || !selectedGuideId || selectedDeviceIds.size === 0 || submitting} onClick={handOver}>{submitting ? <><InlineSpinner size={13} className="border-t-white" />Đang bàn giao…</> : `Bàn giao ${selectedDeviceIds.size || ''} GPS`}</Button></Card>
    </div>}
    <section className="space-y-2"><div className="flex items-center justify-between"><h3 className="text-sm font-semibold text-slate-900">Đã bàn giao trong tour</h3><span className="text-xs text-slate-500">{custody.length} thiết bị</span></div>{custody.length === 0 ? <p className="rounded-lg border border-dashed border-slate-300 px-4 py-5 text-center text-sm text-slate-500">Chưa bàn giao GPS dự phòng cho HDV nào.</p> : <div className="grid gap-2 sm:grid-cols-2 lg:grid-cols-3">{custody.map((item) => { const guide = guides.find((entry) => entry.profileId === item.tourGuideProfileId); return <div key={item.assignmentId} className="rounded-lg border border-emerald-200 bg-emerald-50 px-3 py-2.5"><p className="font-semibold text-emerald-900">{item.deviceCode}</p><p className="mt-1 text-xs text-emerald-800">Đang giữ: {guide?.fullName || 'HDV trong tour'}</p></div> })}</div>}</section>
  </div>
}

export default BackupGpsCustodyTab
