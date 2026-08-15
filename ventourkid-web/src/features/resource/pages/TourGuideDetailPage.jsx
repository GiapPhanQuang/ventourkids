import { useEffect, useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { useForm } from 'react-hook-form'
import { useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'

import ConfirmDialog from '../../../shared/components/ConfirmDialog'
import Button from '../../../shared/components/ui/Button'
import Card from '../../../shared/components/ui/Card'
import PageHeader from '../../../shared/components/ui/PageHeader'
import StatusPill from '../../../shared/components/ui/StatusPill'
import { PERMISSIONS, hasAnyPermission } from '../../auth/accessControl'
import { useAuthStore } from '../../auth/store/authStore'
import {
  activateTourGuide,
  deactivateTourGuide,
  getTourGuide,
  listUnregisteredTourGuideAccounts,
  registerTourGuide,
  updateTourGuide,
} from '../api/tourGuideApi'
import {
  registerTourGuideSchema,
  toRegisterTourGuidePayload,
  toUpdateTourGuidePayload,
  updateTourGuideSchema,
} from '../schemas/tourGuideSchema'
import { Field, inputClasses } from '../components/formPrimitives'

const STATUS_LABELS = { ACTIVE: 'Đang hoạt động', INACTIVE: 'Ngừng hoạt động' }

function TourGuideDetailPage() {
  const { id } = useParams()
  const isNew = id === undefined || id === 'new'
  const navigate = useNavigate()
  const user = useAuthStore((state) => state.user)
  const canManage = hasAnyPermission(user, [PERMISSIONS.TOURGUIDE_MANAGE])

  const [guide, setGuide] = useState(null)
  const [accounts, setAccounts] = useState([])
  const [loading, setLoading] = useState(true)
  const [saving, setSaving] = useState(false)
  const [confirmAction, setConfirmAction] = useState(null)

  const {
    register,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm({
    resolver: zodResolver(isNew ? registerTourGuideSchema : updateTourGuideSchema),
    defaultValues: { accountId: '', licenseUrl: '' },
  })

  useEffect(() => {
    const requests = isNew ? [listUnregisteredTourGuideAccounts()] : [getTourGuide(id)]
    Promise.all(requests)
      .then(([data]) => {
        if (isNew) {
          setAccounts(data)
        } else {
          setGuide(data)
          reset({ accountId: data.accountId ?? '', licenseUrl: data.licenseUrl ?? '' })
        }
      })
      .catch((error) => {
        toast.error(error?.message || 'Không tải được dữ liệu.')
        navigate('/management/tour-guides')
      })
      .finally(() => setLoading(false))
  }, [id, isNew, navigate, reset])

  const [regMode, setRegMode] = useState('SYSTEM_ACCOUNT') // 'SYSTEM_ACCOUNT' | 'OFF_ROSTER'
  const [offRosterForm, setOffRosterForm] = useState({ fullName: '', email: '', phoneNumber: '', licenseUrl: '' })

  const onSubmit = async (values) => {
    setSaving(true)
    try {
      if (isNew) {
        let payload
        if (regMode === 'SYSTEM_ACCOUNT') {
          payload = toRegisterTourGuidePayload(values)
        } else {
          payload = {
            fullName: offRosterForm.fullName,
            email: offRosterForm.email,
            phoneNumber: offRosterForm.phoneNumber,
            licenseUrl: offRosterForm.licenseUrl,
            isOffRoster: true,
          }
        }
        const created = await registerTourGuide(payload)
        toast.success(`Đã đăng ký hướng dẫn viên ${created.guideCode || created.fullName}. Trạng thái: ACTIVE`)
        navigate(`/management/tour-guides/${created.id}`)
      } else {
        const updated = await updateTourGuide(id, toUpdateTourGuidePayload(values))
        setGuide(updated)
        toast.success(`Đã lưu thay đổi cho hướng dẫn viên ${updated.fullName}.`)
      }
    } catch (error) {
      toast.error(error?.message || 'Lưu không thành công.')
    } finally {
      setSaving(false)
    }
  }

  const onChangeStatus = async () => {
    const action = confirmAction
    setConfirmAction(null)
    try {
      const updated = action === 'activate' ? await activateTourGuide(id) : await deactivateTourGuide(id)
      setGuide(updated)
      toast.success(action === 'activate' ? 'Đã kích hoạt hướng dẫn viên. Trạng thái mới: ACTIVE' : 'Đã ngừng hoạt động. Trạng thái mới: INACTIVE')
    } catch (error) {
      toast.error(error?.message || 'Thao tác không thành công.')
    }
  }

  if (loading) return null

  const readOnly = !canManage

  return (
    <>
      <PageHeader
        eyebrow="Quản lý nguồn lực"
        title={isNew ? 'Đăng ký hướng dẫn viên' : guide?.fullName || 'Hướng dẫn viên'}
        description={isNew ? 'Tạo hồ sơ HDV từ tài khoản hệ thống hoặc tạo nhanh HDV ngoài danh mục.' : guide?.guideCode}
        actions={
          !isNew && guide ? (
            <div className="flex items-center gap-2">
              <StatusPill status={guide.status} label={STATUS_LABELS[guide.status]} />
              {canManage && guide.status === 'ACTIVE' ? (
                <Button variant="outline" size="sm" onClick={() => setConfirmAction('deactivate')}>
                  Ngừng hoạt động
                </Button>
              ) : null}
              {canManage && guide.status === 'INACTIVE' ? (
                <Button variant="outline" size="sm" onClick={() => setConfirmAction('activate')}>
                  Kích hoạt
                </Button>
              ) : null}
            </div>
          ) : undefined
        }
      />

      <Card className="max-w-2xl">
        <div className="flex items-center justify-between border-b border-neutral-100 pb-3">
          <p className="text-sm font-semibold text-neutral-900">Thông tin hướng dẫn viên</p>
          {isNew && (
            <div className="inline-flex rounded-lg bg-neutral-100 p-1 text-xs font-medium text-neutral-600">
              <button
                type="button"
                className={`rounded-md px-3 py-1 transition-colors ${regMode === 'SYSTEM_ACCOUNT' ? 'bg-white text-neutral-950 shadow-sm font-bold' : 'hover:text-neutral-900'}`}
                onClick={() => setRegMode('SYSTEM_ACCOUNT')}
              >
                Tài khoản hệ thống
              </button>
              <button
                type="button"
                className={`rounded-md px-3 py-1 transition-colors ${regMode === 'OFF_ROSTER' ? 'bg-white text-neutral-950 shadow-sm font-bold' : 'hover:text-neutral-900'}`}
                onClick={() => setRegMode('OFF_ROSTER')}
              >
                HDV tự do (Off-roster)
              </button>
            </div>
          )}
        </div>

        <form className="mt-4 grid gap-4" onSubmit={handleSubmit(onSubmit)}>
          {isNew ? (
            regMode === 'SYSTEM_ACCOUNT' ? (
              <Field
                label="Tài khoản hướng dẫn viên"
                error={errors.accountId}
                hint={accounts.length === 0 ? 'Không còn tài khoản TOUR_GUIDE nào chưa có hồ sơ.' : 'Chọn tài khoản người dùng có role TOUR_GUIDE.'}
              >
                <select className={inputClasses} {...register('accountId')}>
                  <option value="">— Chọn tài khoản —</option>
                  {accounts.map((a) => (
                    <option key={a.accountId} value={a.accountId}>
                      {a.fullName} · {a.email}
                    </option>
                  ))}
                </select>
              </Field>
            ) : (
              <div className="grid gap-4">
                <Field label="Họ và tên HDV (*)">
                  <input
                    className={inputClasses}
                    placeholder="VD: Nguyễn Văn A"
                    value={offRosterForm.fullName}
                    onChange={(e) => setOffRosterForm((p) => ({ ...p, fullName: e.target.value }))}
                  />
                </Field>
                <div className="grid grid-cols-2 gap-4">
                  <Field label="Số điện thoại (*)">
                    <input
                      className={inputClasses}
                      placeholder="0901234567"
                      value={offRosterForm.phoneNumber}
                      onChange={(e) => setOffRosterForm((p) => ({ ...p, phoneNumber: e.target.value }))}
                    />
                  </Field>
                  <Field label="Email liên hệ">
                    <input
                      className={inputClasses}
                      placeholder="hdv@example.com"
                      value={offRosterForm.email}
                      onChange={(e) => setOffRosterForm((p) => ({ ...p, email: e.target.value }))}
                    />
                  </Field>
                </div>
              </div>
            )
          ) : (
            <div className="grid grid-cols-2 gap-4">
              <Field label="Mã HDV">
                <input className={inputClasses} value={guide?.guideCode ?? ''} disabled />
              </Field>
              <Field label="Email">
                <input className={inputClasses} value={guide?.email ?? ''} disabled />
              </Field>
              <Field label="Họ tên">
                <input className={inputClasses} value={guide?.fullName ?? ''} disabled />
              </Field>
              <Field label="Số điện thoại">
                <input className={inputClasses} value={guide?.phoneNumber ?? ''} disabled />
              </Field>
            </div>
          )}

          <Field label="Link giấy phép/hồ sơ (tuỳ chọn)" error={errors.licenseUrl}>
            <input
              className={inputClasses}
              disabled={readOnly}
              placeholder="https://..."
              {...(isNew && regMode === 'OFF_ROSTER'
                ? {
                    value: offRosterForm.licenseUrl,
                    onChange: (e) => setOffRosterForm((p) => ({ ...p, licenseUrl: e.target.value })),
                  }
                : register('licenseUrl'))}
            />
          </Field>

          <div className="mt-1 flex gap-2">
            {canManage ? (
              <Button
                type="submit"
                disabled={saving || (isNew && regMode === 'SYSTEM_ACCOUNT' && accounts.length === 0) || (isNew && regMode === 'OFF_ROSTER' && !offRosterForm.fullName.trim())}
                data-testid="add-guide"
              >
                {isNew ? 'Đăng ký HDV' : 'Lưu thay đổi'}
              </Button>
            ) : null}
            <Button type="button" variant="ghost" onClick={() => navigate('/management/tour-guides')}>
              {readOnly ? 'Quay lại' : 'Huỷ'}
            </Button>
          </div>
        </form>
      </Card>

      <ConfirmDialog
        open={confirmAction !== null}
        title={confirmAction === 'activate' ? 'Kích hoạt hướng dẫn viên?' : 'Ngừng hoạt động?'}
        description={
          confirmAction === 'activate'
            ? 'Hướng dẫn viên sẽ có thể được phân công cho các tour mới.'
            : 'Hướng dẫn viên sẽ không thể được phân công cho tour mới. Dữ liệu lịch sử vẫn được giữ nguyên.'
        }
        confirmText={confirmAction === 'activate' ? 'Kích hoạt' : 'Ngừng hoạt động'}
        cancelText="Huỷ"
        onClose={() => setConfirmAction(null)}
        onConfirm={onChangeStatus}
      />
    </>
  )
}

export default TourGuideDetailPage
