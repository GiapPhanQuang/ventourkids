import { useEffect, useState } from 'react'
import { Building2, Check, Plus, Search, X } from 'lucide-react'
import { useNavigate } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../../shared/components/ui/Button'
import Card from '../../../../shared/components/ui/Card'
import InlineSpinner from '../../../../shared/components/ui/InlineSpinner'
import PageHeader from '../../../../shared/components/ui/PageHeader'
import { createBooking } from '../../api/bookingApi'
import {
  checkManagedSchoolDuplicates,
  createManagedSchool,
  extractSchoolDuplicate,
  searchManagedSchools,
} from '../../api/managedSchoolApi'
import { listTourPackages } from '../../../tourpackage/api/tourPackageApi'

const inputClass = 'w-full rounded-xl border border-neutral-200 px-4 py-2.5 text-sm outline-none'

/**
 * Sale tạo booking cho trường KHÔNG dùng hệ thống (kênh OFFLINE, ADR-ALT-01).
 * Bước 1: chọn trường/người liên hệ có sẵn (chống trùng) hoặc tạo mới inline.
 * Bước 2: thông tin booking — sale tạo là sale sở hữu, không round-robin.
 */
function CreateOfflineBookingPage() {
  const navigate = useNavigate()

  // Bước 1 — trường + người liên hệ
  const [query, setQuery] = useState('')
  const [results, setResults] = useState([])
  const [searched, setSearched] = useState(false)
  const [selected, setSelected] = useState(null) // {schoolId, schoolName, profileId, contactFullName, contactPhone}
  const [creatingSchool, setCreatingSchool] = useState(false)
  const [duplicateHints, setDuplicateHints] = useState([])
  const [conflictSchool, setConflictSchool] = useState(null)
  const [newSchool, setNewSchool] = useState({
    name: '', addressLine: '', phone: '', email: '',
    contactFullName: '', contactPositionTitle: '', contactPhone: '', contactEmail: '',
  })

  // Bước 2 — thông tin booking
  const [form, setForm] = useState({ expectedStudentCount: '', targetGrade: '', desiredTourDate: '', specialRequirements: '', tourPackageId: '' })
  const [submitting, setSubmitting] = useState(false)
  const [tourPackages, setTourPackages] = useState([])

  useEffect(() => {
    listTourPackages({ status: 'PUBLISHED' })
      .then(setTourPackages)
      .catch((error) => {
        setTourPackages([])
        toast.error(error?.message || 'Không tải được danh sách gói tour.')
      })
  }, [])

  const handleSearch = async () => {
    if (!query.trim()) return
    try {
      const found = await searchManagedSchools(query.trim())
      setResults(found)
      setSearched(true)
    } catch (error) {
      toast.error(error?.message || 'Không tìm được trường.')
    }
  }

  const handleCreateSchool = async () => {
    setConflictSchool(null)
    try {
      const hints = await checkManagedSchoolDuplicates({
        name: newSchool.name,
        addressLine: newSchool.addressLine,
        phone: newSchool.phone,
      })
      setDuplicateHints(hints || [])
      const hard = (hints || []).find((h) => h.matchStrength === 'HARD')
      if (hard) {
        setConflictSchool(hard)
        toast.error(`Trường có thể đã tồn tại: ${hard.name}. Hãy chọn trường có sẵn.`)
        return
      }

      const created = await createManagedSchool(newSchool)
      setSelected(created)
      setCreatingSchool(false)
      setDuplicateHints([])
      toast.success(`Đã tạo trường "${created.schoolName}" cùng người liên hệ.`)
    } catch (error) {
      const dup = extractSchoolDuplicate(error)
      if (dup) {
        setConflictSchool(dup)
        setDuplicateHints(error?.details?.details?.matches || [dup])
        // Reload search so sale can pick existing profile
        setQuery(dup.name || newSchool.name)
        try {
          const found = await searchManagedSchools(dup.name || newSchool.name)
          setResults(found)
          setSearched(true)
        } catch {
          /* ignore */
        }
      }
      toast.error(error?.message || 'Không thể tạo trường.')
    }
  }

  const selectDuplicateSchool = async (dup) => {
    if (!dup?.schoolId) return
    try {
      const found = await searchManagedSchools(dup.name || '')
      const withProfile = found.find((r) => r.schoolId === dup.schoolId && r.profileId)
      if (withProfile) {
        setSelected(withProfile)
        setCreatingSchool(false)
        setConflictSchool(null)
        setDuplicateHints([])
        toast.success(`Đã chọn trường có sẵn: ${withProfile.schoolName}`)
        return
      }
      setResults(found)
      setSearched(true)
      setCreatingSchool(false)
      toast.message('Trường đã có trong hệ thống — chọn người liên hệ bên dưới.')
    } catch (error) {
      toast.error(error?.message || 'Không tải được trường trùng.')
    }
  }

  const setNS = (key) => (e) => setNewSchool((p) => ({ ...p, [key]: e.target.value }))

  const handleSubmit = async (e) => {
    e.preventDefault()
    if (!selected?.profileId) {
      toast.error('Chọn hoặc tạo trường + người liên hệ trước.')
      return
    }
    if (!form.expectedStudentCount || !form.targetGrade.trim() || !form.desiredTourDate) {
      toast.error('Điền đủ số học sinh, khối lớp và ngày tham quan dự kiến.')
      return
    }
    setSubmitting(true)
    try {
      const booking = await createBooking({
        channel: 'OFFLINE',
        schoolRepresentativeProfileId: selected.profileId,
        expectedStudentCount: Number(form.expectedStudentCount),
        targetGrade: form.targetGrade.trim(),
        desiredTourDate: form.desiredTourDate,
        specialRequirements: form.specialRequirements.trim() || undefined,
        tourPackageId: form.tourPackageId || undefined,
      })
      toast.success('Đã tạo booking cho trường.')
      navigate(`/sales/bookings/${booking.id}`)
    } catch (error) {
      toast.error(error?.message || 'Không thể tạo booking.')
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <>
      <PageHeader
        crumbs={[{ label: 'Danh sách booking', to: '/sales/bookings' }, { label: 'Tạo booking' }]}
        title="Tạo booking — trường chưa dùng hệ thống"
        description="Trường liên hệ qua điện thoại/email; bạn nhập yêu cầu hộ và quản lý toàn bộ quy trình."
      />

      <div className="space-y-6">
        {/* Bước 1 — Trường & người liên hệ */}
        <Card className="max-w-2xl">
          <p className="flex items-center gap-2 text-sm font-semibold text-neutral-900">
            <Building2 size={15} /> Bước 1 — Trường & người liên hệ
          </p>

          {selected ? (
            <div className="mt-3 flex flex-wrap items-center justify-between gap-2 rounded-xl bg-emerald-50 px-4 py-3">
              <div className="text-sm">
                <p className="font-medium text-neutral-900">
                  <Check size={14} className="mr-1 inline text-emerald-600" />
                  {selected.schoolName}
                </p>
                <p className="mt-0.5 text-xs text-neutral-500">
                  Người liên hệ: {selected.contactFullName || 'Chưa có'}
                  {selected.contactPhone ? ` · ${selected.contactPhone}` : ''}
                </p>
              </div>
              <Button type="button" variant="ghost" size="sm" onClick={() => setSelected(null)}>
                Chọn lại
              </Button>
            </div>
          ) : (
            <>
              <div className="mt-3 flex flex-wrap items-center gap-2">
                <input
                  placeholder="Tìm trường theo tên..."
                  value={query}
                  onChange={(e) => setQuery(e.target.value)}
                  onKeyDown={(e) => { if (e.key === 'Enter') { e.preventDefault(); handleSearch() } }}
                  className="min-w-[220px] flex-1 rounded-xl border border-neutral-200 px-4 py-2.5 text-sm outline-none"
                />
                <Button type="button" variant="outline" size="sm" icon={<Search size={14} />} onClick={handleSearch}>
                  Tìm
                </Button>
                <Button type="button" variant="ghost" size="sm" icon={<Plus size={14} />} onClick={() => setCreatingSchool((v) => !v)}>
                  {creatingSchool ? 'Đóng' : 'Tạo trường mới'}
                </Button>
              </div>

              {searched && results.length === 0 && !creatingSchool ? (
                <p className="mt-2 text-sm text-neutral-400">Không tìm thấy — hãy tạo trường mới.</p>
              ) : null}

              {results.length > 0 ? (
                <div className="mt-3 space-y-2">
                  {results.map((r) => (
                    <button
                      key={`${r.schoolId}-${r.profileId || 'none'}`}
                      type="button"
                      disabled={!r.profileId}
                      onClick={() => setSelected(r)}
                      className="flex w-full items-center justify-between rounded-xl border border-neutral-200 px-4 py-2.5 text-left text-sm hover:bg-neutral-50 disabled:opacity-60"
                    >
                      <span>
                        <span className="font-medium text-neutral-900">{r.schoolName}</span>
                        <span className="mt-0.5 block text-xs text-neutral-400">
                          {r.profileId
                            ? `Liên hệ: ${r.contactFullName}${r.contactPhone ? ` · ${r.contactPhone}` : ''}${r.hasAccount ? ' · đã có tài khoản' : ''}`
                            : 'Trường chưa có người liên hệ — báo quản trị viên'}
                        </span>
                      </span>
                      {r.profileId ? <span className="text-xs text-neutral-400">Chọn</span> : null}
                    </button>
                  ))}
                </div>
              ) : null}

              {creatingSchool ? (
                <div className="mt-3 space-y-2 rounded-xl border border-dashed border-neutral-200 p-3">
                  <div className="flex items-center justify-between">
                    <p className="text-xs font-medium text-neutral-600">Tạo trường mới + người liên hệ</p>
                    <button type="button" onClick={() => setCreatingSchool(false)} className="text-neutral-400">
                      <X size={14} />
                    </button>
                  </div>
                  <div className="grid gap-2 sm:grid-cols-2">
                    <input placeholder="Tên trường *" value={newSchool.name} onChange={setNS('name')} className={inputClass} />
                    <input placeholder="SĐT trường *" value={newSchool.phone} onChange={setNS('phone')} className={inputClass} />
                    <input placeholder="Địa chỉ *" value={newSchool.addressLine} onChange={setNS('addressLine')} className={`${inputClass} sm:col-span-2`} />
                    <input placeholder="Email trường" value={newSchool.email} onChange={setNS('email')} className={`${inputClass} sm:col-span-2`} />
                    <input placeholder="Họ tên người liên hệ *" value={newSchool.contactFullName} onChange={setNS('contactFullName')} className={inputClass} />
                    <input placeholder="Chức vụ (vd: Hiệu phó)" value={newSchool.contactPositionTitle} onChange={setNS('contactPositionTitle')} className={inputClass} />
                    <input placeholder="SĐT người liên hệ *" value={newSchool.contactPhone} onChange={setNS('contactPhone')} className={inputClass} />
                    <input placeholder="Email người liên hệ" value={newSchool.contactEmail} onChange={setNS('contactEmail')} className={inputClass} />
                  </div>

                  {(conflictSchool || duplicateHints.length > 0) && (
                    <div className="rounded-xl border border-amber-200 bg-amber-50 px-3 py-2 text-sm text-amber-900">
                      <p className="font-medium">Phát hiện trường có thể trùng</p>
                      <ul className="mt-2 space-y-2">
                        {(duplicateHints.length ? duplicateHints : [conflictSchool]).filter(Boolean).map((dup) => (
                          <li key={dup.schoolId} className="flex items-start justify-between gap-2">
                            <span>
                              <span className="font-medium">{dup.name}</span>
                              <span className="mt-0.5 block text-xs text-amber-800/80">
                                {dup.addressLine || '—'}
                                {dup.reason ? ` · ${dup.reason}` : ''}
                                {dup.matchStrength ? ` · ${dup.matchStrength}` : ''}
                              </span>
                            </span>
                            <Button type="button" size="sm" variant="outline" onClick={() => selectDuplicateSchool(dup)}>
                              Chọn
                            </Button>
                          </li>
                        ))}
                      </ul>
                    </div>
                  )}

                  <Button type="button" size="sm" onClick={handleCreateSchool}>
                    Tạo & chọn trường này
                  </Button>
                </div>
              ) : null}
            </>
          )}
        </Card>

        {/* Bước 2 — Thông tin booking */}
        <Card className="max-w-2xl">
          <p className="text-sm font-semibold text-neutral-900">Bước 2 — Thông tin yêu cầu</p>
          <form noValidate onSubmit={handleSubmit}>
            <div className="mt-3 grid gap-4 sm:grid-cols-2">
              <label className="block">
                <span className="mb-1.5 block text-xs font-medium text-neutral-500">Số học sinh dự kiến *</span>
                <input
                  type="number"
                  min={1}
                  onWheel={(e) => e.currentTarget.blur()}
                  value={form.expectedStudentCount}
                  onChange={(e) => setForm((p) => ({ ...p, expectedStudentCount: e.target.value }))}
                  className={inputClass}
                />
              </label>
              <label className="block">
                <span className="mb-1.5 block text-xs font-medium text-neutral-500">Khối lớp mục tiêu *</span>
                <input
                  placeholder="Ví dụ: Khối 3, Lớp 4A..."
                  value={form.targetGrade}
                  onChange={(e) => setForm((p) => ({ ...p, targetGrade: e.target.value }))}
                  className={inputClass}
                />
              </label>
              <label className="block">
                <span className="mb-1.5 block text-xs font-medium text-neutral-500">Ngày chuyến tham quan dự kiến *</span>
                <input
                  type="date"
                  value={form.desiredTourDate}
                  onChange={(e) => setForm((p) => ({ ...p, desiredTourDate: e.target.value }))}
                  className={inputClass}
                />
              </label>
              <label className="block sm:col-span-2">
                <span className="mb-1.5 block text-xs font-medium text-neutral-500">Gói tour tham khảo (tuỳ chọn)</span>
                <select
                  value={form.tourPackageId}
                  onChange={(e) => setForm((p) => ({ ...p, tourPackageId: e.target.value }))}
                  className={inputClass}
                >
                  <option value="">— Không dùng gói tour có sẵn —</option>
                  {tourPackages.map((pkg) => (
                    <option key={pkg.id} value={pkg.id}>
                      {pkg.name}
                    </option>
                  ))}
                </select>
                <p className="mt-1 text-xs text-neutral-400">
                  Chọn để lúc tạo đề xuất tự nạp sẵn giá và lịch trình mẫu — vẫn chỉnh sửa được trước khi gửi.
                </p>
              </label>
              <label className="block sm:col-span-2">
                <span className="mb-1.5 block text-xs font-medium text-neutral-500">Yêu cầu đặc biệt / ghi chú tư vấn</span>
                <textarea
                  rows={3}
                  placeholder="Ghi lại yêu cầu trường trao đổi qua điện thoại..."
                  value={form.specialRequirements}
                  onChange={(e) => setForm((p) => ({ ...p, specialRequirements: e.target.value }))}
                  className={inputClass}
                />
              </label>
            </div>
            <div className="mt-5 flex gap-2">
              <Button type="submit" disabled={submitting}>
                {submitting ? (
                  <>
                    <InlineSpinner size={12} className="border-t-white" />
                    Đang tạo…
                  </>
                ) : (
                  'Tạo booking'
                )}
              </Button>
              <Button to="/sales/bookings" variant="ghost">
                Huỷ
              </Button>
            </div>
          </form>
        </Card>
      </div>
    </>
  )
}

export default CreateOfflineBookingPage
