import { useEffect, useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { Plus, Trash2, X } from 'lucide-react'
import { useForm } from 'react-hook-form'
import { useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../../shared/components/ui/Button'
import Card from '../../../../shared/components/ui/Card'
import PageHeader from '../../../../shared/components/ui/PageHeader'
import { createProposal, getBooking } from '../../api/bookingApi'
import { createProposalSchema } from '../../schemas/bookingSchemas'
import { createActivity, listActivities } from '../../../activity/api/activityApi'
import { listDestinations } from '../../../destination/api/destinationApi'

const inputClass = (hasError) =>
  `w-full rounded-xl border px-4 py-2.5 text-sm outline-none ${hasError ? 'border-red-400' : 'border-neutral-200'}`

function CreateProposalPage() {
  const { id: bookingId } = useParams()
  const navigate = useNavigate()

  const [activities, setActivities] = useState([])
  const [destinations, setDestinations] = useState([])
  const [selected, setSelected] = useState([]) // [{activityId, activityName, destinationName}]
  const [pickerId, setPickerId] = useState('')
  const [creatingActivity, setCreatingActivity] = useState(false)
  const [newActivity, setNewActivity] = useState({ name: '', destinationId: '' })

  const {
    register,
    handleSubmit,
    reset,
    watch,
    formState: { errors, isSubmitting },
  } = useForm({
    resolver: zodResolver(createProposalSchema),
    defaultValues: {
      numberOfStudents: '',
      numberOfTourGuides: 0,
      numberOfTrackers: 0,
      numberOfVehicles: 0,
      vehicleType: '',
      pricePerStudent: '',
      depositPercent: 30,
      otherInfo: '',
    },
  })

  useEffect(() => {
    // Prefill số học sinh từ thông tin booking.
    getBooking(bookingId)
      .then((b) => reset((prev) => ({ ...prev, numberOfStudents: b.expectedStudentCount })))
      .catch(() => {})
    listActivities({ status: 'ACTIVE' }).then(setActivities).catch(() => setActivities([]))
    listDestinations({ status: 'ACTIVE' }).then(setDestinations).catch(() => setDestinations([]))
  }, [bookingId, reset])

  const price = Number(watch('pricePerStudent')) || 0
  const students = Number(watch('numberOfStudents')) || 0
  const percent = Number(watch('depositPercent')) || 0
  const depositAmount = Math.round((price * students * percent) / 100)

  const availableActivities = activities.filter((a) => !selected.some((s) => s.activityId === a.id))

  const addActivity = () => {
    const found = activities.find((a) => a.id === pickerId)
    if (!found) return
    setSelected((prev) => [
      ...prev,
      { activityId: found.id, activityName: found.name, destinationName: found.destinationName },
    ])
    setPickerId('')
  }

  const handleCreateActivity = async () => {
    if (!newActivity.name.trim() || !newActivity.destinationId) {
      toast.error('Nhập tên hoạt động và chọn điểm đến.')
      return
    }
    try {
      const created = await createActivity({ name: newActivity.name.trim(), destinationId: newActivity.destinationId })
      setActivities((prev) => [...prev, created])
      setSelected((prev) => [
        ...prev,
        { activityId: created.id, activityName: created.name, destinationName: created.destinationName },
      ])
      setNewActivity({ name: '', destinationId: '' })
      setCreatingActivity(false)
      toast.success('Đã tạo hoạt động mới và thêm vào đề xuất.')
    } catch (error) {
      toast.error(error?.message || 'Không thể tạo hoạt động.')
    }
  }

  const onSubmit = async (values) => {
    try {
      const payload = {
        ...values,
        itineraryItems: selected.map((s) => ({ activityId: s.activityId })),
      }
      await createProposal(bookingId, payload)
      toast.success('Đã gửi đề xuất.')
      navigate(`/sales/bookings/${bookingId}`)
    } catch (error) {
      toast.error(error?.message || 'Không thể tạo đề xuất.')
    }
  }

  return (
    <>
      <PageHeader
        crumbs={[
          { label: 'Booking Queue', to: '/sales/bookings' },
          { label: bookingId, to: `/sales/bookings/${bookingId}` },
          { label: 'Tạo đề xuất' },
        ]}
        title="Tạo Đề xuất / Báo giá"
      />

      <form noValidate onSubmit={handleSubmit(onSubmit)} className="space-y-6">
        {/* Hoạt động / lịch trình */}
        <Card className="max-w-2xl">
          <p className="text-sm font-semibold text-neutral-900">Hoạt động trong chuyến đi</p>
          <p className="mt-1 text-xs text-neutral-400">Chọn hoạt động có sẵn hoặc tạo mới ngay tại đây.</p>

          {selected.length > 0 ? (
            <div className="mt-3 space-y-2">
              {selected.map((s) => (
                <div key={s.activityId} className="flex items-center justify-between rounded-lg bg-neutral-50 px-3.5 py-2.5">
                  <div className="text-sm">
                    <span className="font-medium text-neutral-900">{s.activityName}</span>
                    {s.destinationName ? <span className="text-neutral-400"> · {s.destinationName}</span> : null}
                  </div>
                  <button
                    type="button"
                    onClick={() => setSelected((prev) => prev.filter((x) => x.activityId !== s.activityId))}
                    className="text-neutral-400 hover:text-red-500"
                  >
                    <Trash2 size={15} />
                  </button>
                </div>
              ))}
            </div>
          ) : (
            <p className="mt-3 text-sm text-neutral-400">Chưa có hoạt động nào.</p>
          )}

          <div className="mt-3 flex flex-wrap items-center gap-2">
            <select
              value={pickerId}
              onChange={(e) => setPickerId(e.target.value)}
              className="min-w-[220px] flex-1 rounded-xl border border-neutral-200 px-3 py-2 text-sm outline-none"
            >
              <option value="">— Chọn hoạt động có sẵn —</option>
              {availableActivities.map((a) => (
                <option key={a.id} value={a.id}>
                  {a.name}
                  {a.destinationName ? ` (${a.destinationName})` : ''}
                </option>
              ))}
            </select>
            <Button type="button" variant="outline" size="sm" icon={<Plus size={14} />} onClick={addActivity}>
              Thêm
            </Button>
            <Button
              type="button"
              variant="ghost"
              size="sm"
              onClick={() => setCreatingActivity((v) => !v)}
            >
              {creatingActivity ? 'Đóng' : 'Tạo hoạt động mới'}
            </Button>
          </div>

          {creatingActivity ? (
            <div className="mt-3 space-y-2 rounded-xl border border-dashed border-neutral-200 p-3">
              <div className="flex items-center justify-between">
                <p className="text-xs font-medium text-neutral-600">Tạo hoạt động mới</p>
                <button type="button" onClick={() => setCreatingActivity(false)} className="text-neutral-400">
                  <X size={14} />
                </button>
              </div>
              <input
                placeholder="Tên hoạt động (vd: Tham quan bảo tàng)"
                value={newActivity.name}
                onChange={(e) => setNewActivity((p) => ({ ...p, name: e.target.value }))}
                className="w-full rounded-xl border border-neutral-200 px-3 py-2 text-sm outline-none"
              />
              <select
                value={newActivity.destinationId}
                onChange={(e) => setNewActivity((p) => ({ ...p, destinationId: e.target.value }))}
                className="w-full rounded-xl border border-neutral-200 px-3 py-2 text-sm outline-none"
              >
                <option value="">— Chọn điểm đến —</option>
                {destinations.map((d) => (
                  <option key={d.id} value={d.id}>
                    {d.destinationName || d.name}
                  </option>
                ))}
              </select>
              {destinations.length === 0 ? (
                <p className="text-xs text-amber-600">
                  Chưa có điểm đến nào — cần tạo điểm đến trong mục Quản lý danh mục trước.
                </p>
              ) : null}
              <Button type="button" size="sm" onClick={handleCreateActivity}>
                Tạo & thêm vào đề xuất
              </Button>
            </div>
          ) : null}
        </Card>

        {/* Số lượng & giá */}
        <Card className="max-w-2xl">
          <div className="grid gap-4 sm:grid-cols-2">
            <label className="block">
              <span className="mb-1.5 block text-xs font-medium text-neutral-500">Số học sinh</span>
              <input type="number" className={inputClass(errors.numberOfStudents)} {...register('numberOfStudents')} />
              {errors.numberOfStudents && <p className="mt-1 text-xs text-red-500">{errors.numberOfStudents.message}</p>}
            </label>
            <label className="block">
              <span className="mb-1.5 block text-xs font-medium text-neutral-500">Số hướng dẫn viên</span>
              <input type="number" className={inputClass()} {...register('numberOfTourGuides')} />
            </label>
            <label className="block">
              <span className="mb-1.5 block text-xs font-medium text-neutral-500">Số xe</span>
              <input type="number" className={inputClass()} {...register('numberOfVehicles')} />
            </label>
            <label className="block">
              <span className="mb-1.5 block text-xs font-medium text-neutral-500">Loại xe</span>
              <input placeholder="Vd: Xe 45 chỗ" className={inputClass()} {...register('vehicleType')} />
            </label>
            <label className="block">
              <span className="mb-1.5 block text-xs font-medium text-neutral-500">Giá / học sinh (đ)</span>
              <input type="number" className={inputClass(errors.pricePerStudent)} {...register('pricePerStudent')} />
              {errors.pricePerStudent && <p className="mt-1 text-xs text-red-500">{errors.pricePerStudent.message}</p>}
            </label>
            <label className="block">
              <span className="mb-1.5 block text-xs font-medium text-neutral-500">Đặt cọc (%)</span>
              <input type="number" step="0.1" className={inputClass(errors.depositPercent)} {...register('depositPercent')} />
              {errors.depositPercent && <p className="mt-1 text-xs text-red-500">{errors.depositPercent.message}</p>}
            </label>
            <div className="sm:col-span-2 rounded-xl bg-neutral-50 px-4 py-3">
              <span className="text-xs text-neutral-500">Tiền đặt cọc (tự tính)</span>
              <p className="mt-0.5 text-lg font-semibold text-neutral-900">
                {depositAmount.toLocaleString('vi-VN')} đ
              </p>
              <p className="text-xs text-neutral-400">
                = {price.toLocaleString('vi-VN')}đ × {students} HS × {percent}%
              </p>
            </div>
            <label className="block sm:col-span-2">
              <span className="mb-1.5 block text-xs font-medium text-neutral-500">Thông tin khác</span>
              <textarea
                rows={3}
                className={inputClass(errors.otherInfo)}
                placeholder="Vd: Giá bao gồm ăn trưa, nước uống. Không bao gồm bảo hiểm nâng cao, chi phí phát sinh cá nhân."
                {...register('otherInfo')}
              />
              {errors.otherInfo && <p className="mt-1 text-xs text-red-500">{errors.otherInfo.message}</p>}
            </label>
          </div>
          <div className="mt-5 flex gap-2">
            <Button type="submit" disabled={isSubmitting}>
              Gửi đề xuất
            </Button>
            <Button to={`/sales/bookings/${bookingId}`} variant="ghost">
              Huỷ
            </Button>
          </div>
        </Card>
      </form>
    </>
  )
}

export default CreateProposalPage
