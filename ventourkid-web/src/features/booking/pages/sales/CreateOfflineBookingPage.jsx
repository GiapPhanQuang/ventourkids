import { useEffect, useState } from 'react'
import {
  Building2,
  CalendarDays,
  Check,
  ClipboardList,
  LoaderCircle,
  Plus,
  Search,
  UserRound,
  Users,
  X,
} from 'lucide-react'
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

const fieldClass =
  'h-12 w-full rounded-xl border border-neutral-200 bg-neutral-50 px-4 text-base text-neutral-900 outline-none transition placeholder:text-neutral-400 focus:border-teal-600 focus:bg-white focus:ring-2 focus:ring-teal-600/20 disabled:cursor-not-allowed disabled:opacity-60'

const labelClass = 'mb-2 block text-sm font-semibold text-neutral-800'

/**
 * Sale tạo booking cho trường KHÔNG dùng hệ thống (kênh OFFLINE, ADR-ALT-01).
 * Bước 1: chọn trường/người liên hệ có sẵn (chống trùng) hoặc tạo mới inline.
 * Bước 2: thông tin booking — sale tạo là sale sở hữu, không round-robin.
 */
function CreateOfflineBookingPage() {
  const navigate = useNavigate()

  const [query, setQuery] = useState('')
  const [results, setResults] = useState([])
  const [searched, setSearched] = useState(false)
  const [searching, setSearching] = useState(false)
  const [selected, setSelected] = useState(null)
  const [creatingSchool, setCreatingSchool] = useState(false)
  const [creatingSchoolBusy, setCreatingSchoolBusy] = useState(false)
  const [duplicateHints, setDuplicateHints] = useState([])
  const [conflictSchool, setConflictSchool] = useState(null)
  const [newSchool, setNewSchool] = useState({
    name: '',
    addressLine: '',
    phone: '',
    email: '',
    contactFullName: '',
    contactPositionTitle: '',
    contactPhone: '',
    contactEmail: '',
  })

  const [form, setForm] = useState({
    expectedStudentCount: '',
    targetGrade: '',
    desiredTourDate: '',
    specialRequirements: '',
    tourPackageId: '',
  })
  const [fieldErrors, setFieldErrors] = useState({})
  const [submitting, setSubmitting] = useState(false)
  const [tourPackages, setTourPackages] = useState([])
  const [packagesLoading, setPackagesLoading] = useState(true)
  const [packagesError, setPackagesError] = useState(null)

  useEffect(() => {
    setPackagesLoading(true)
    setPackagesError(null)
    listTourPackages({ status: 'PUBLISHED' })
      .then((data) => {
        setTourPackages(Array.isArray(data) ? data : [])
      })
      .catch((error) => {
        setTourPackages([])
        setPackagesError(error?.message || 'Không tải được danh sách gói tour.')
        toast.error(error?.message || 'Không tải được danh sách gói tour.')
      })
      .finally(() => setPackagesLoading(false))
  }, [])

  const step1Done = Boolean(selected?.profileId)
  const step2Ready =
    form.expectedStudentCount !== '' &&
    form.expectedStudentCount != null &&
    Number(form.expectedStudentCount) >= 0 &&
    Boolean(form.targetGrade.trim()) &&
    Boolean(form.desiredTourDate)

  const handleSearch = async () => {
    if (!query.trim()) {
      toast.error('Nhập tên trường để tìm kiếm.')
      return
    }
    setSearching(true)
    try {
      const found = await searchManagedSchools(query.trim())
      setResults(found)
      setSearched(true)
    } catch (error) {
      toast.error(error?.message || 'Không tìm được trường.')
    } finally {
      setSearching(false)
    }
  }

  const handleCreateSchool = async () => {
    if (!newSchool.name.trim() || !newSchool.phone.trim() || !newSchool.addressLine.trim()) {
      toast.error('Điền đủ tên trường, SĐT và địa chỉ.')
      return
    }
    if (!newSchool.contactFullName.trim() || !newSchool.contactPhone.trim()) {
      toast.error('Điền đủ họ tên và SĐT người liên hệ.')
      return
    }

    setConflictSchool(null)
    setCreatingSchoolBusy(true)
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
    } finally {
      setCreatingSchoolBusy(false)
    }
  }

  const selectDuplicateSchool = async (dup) => {
    if (!dup?.schoolId) return
    setSearching(true)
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
    } finally {
      setSearching(false)
    }
  }

  const setNS = (key) => (e) => setNewSchool((p) => ({ ...p, [key]: e.target.value }))

  const validateStep2 = () => {
    const next = {}
    if (form.expectedStudentCount === '' || form.expectedStudentCount == null
        || Number(form.expectedStudentCount) < 0) {
      next.expectedStudentCount = 'Số học sinh không được âm.'
    }
    if (!form.targetGrade.trim()) next.targetGrade = 'Nhập khối lớp mục tiêu.'
    if (!form.desiredTourDate) next.desiredTourDate = 'Chọn ngày tham quan dự kiến.'
    setFieldErrors(next)
    return Object.keys(next).length === 0
  }

  const handleSubmit = async (e) => {
    e.preventDefault()
    if (!selected?.profileId) {
      toast.error('Chọn hoặc tạo trường + người liên hệ trước.')
      return
    }
    if (!validateStep2()) {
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
        crumbs={[
          { label: 'Danh sách booking', to: '/sales/bookings' },
          { label: 'Tạo booking' },
        ]}
        eyebrow="Nhân viên kinh doanh"
        title="Tạo booking offline"
        description="Dành cho trường liên hệ qua điện thoại/email và chưa dùng hệ thống. Bạn nhập yêu cầu hộ và quản lý toàn bộ quy trình."
      />

      {/* Step progress */}
      <nav aria-label="Tiến trình tạo booking" className="mb-6">
        <ol className="grid gap-3 sm:grid-cols-2">
          <li
            className={`flex items-center gap-3 rounded-2xl border px-4 py-3 ${
              step1Done
                ? 'border-teal-200 bg-teal-50'
                : 'border-neutral-200 bg-white'
            }`}
          >
            <span
              className={`grid size-9 place-items-center rounded-full text-sm font-bold ${
                step1Done ? 'bg-teal-600 text-white' : 'bg-neutral-900 text-white'
              }`}
            >
              {step1Done ? <Check size={16} strokeWidth={2.5} /> : '1'}
            </span>
            <div>
              <p className="text-sm font-bold text-neutral-900">Trường & người liên hệ</p>
              <p className="text-xs text-neutral-500">
                {step1Done ? selected.schoolName : 'Tìm hoặc tạo trường'}
              </p>
            </div>
          </li>
          <li
            className={`flex items-center gap-3 rounded-2xl border px-4 py-3 ${
              step1Done && step2Ready
                ? 'border-teal-200 bg-teal-50'
                : step1Done
                  ? 'border-neutral-200 bg-white'
                  : 'border-neutral-200 bg-neutral-50 opacity-70'
            }`}
          >
            <span
              className={`grid size-9 place-items-center rounded-full text-sm font-bold ${
                step1Done && step2Ready
                  ? 'bg-teal-600 text-white'
                  : step1Done
                    ? 'bg-neutral-900 text-white'
                    : 'bg-neutral-300 text-neutral-600'
              }`}
            >
              {step1Done && step2Ready ? <Check size={16} strokeWidth={2.5} /> : '2'}
            </span>
            <div>
              <p className="text-sm font-bold text-neutral-900">Thông tin yêu cầu</p>
              <p className="text-xs text-neutral-500">Số HS, khối lớp, ngày tour</p>
            </div>
          </li>
        </ol>
      </nav>

      <form noValidate className="w-full space-y-6" onSubmit={handleSubmit}>
        {/* Step 1 */}
        <Card className="!p-6">
          <div className="flex items-start gap-3">
            <span className="grid size-10 shrink-0 place-items-center rounded-xl bg-teal-50 text-teal-700">
              <Building2 size={20} />
            </span>
            <div>
              <h2 className="text-lg font-bold text-neutral-900">Bước 1 — Trường & người liên hệ</h2>
              <p className="mt-1 text-sm leading-6 text-neutral-600">
                Ưu tiên tìm trường đã có để tránh trùng. Chỉ tạo mới khi chắc chắn chưa tồn tại.
              </p>
            </div>
          </div>

          {selected ? (
            <div className="mt-5 flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-emerald-200 bg-emerald-50 px-4 py-4">
              <div className="min-w-0">
                <p className="flex items-center gap-2 text-base font-bold text-neutral-900">
                  <Check className="shrink-0 text-emerald-600" size={18} />
                  {selected.schoolName}
                </p>
                <p className="mt-1 flex items-center gap-2 text-sm text-neutral-600">
                  <UserRound size={15} className="shrink-0 text-neutral-400" />
                  {selected.contactFullName || 'Chưa có người liên hệ'}
                  {selected.contactPhone ? ` · ${selected.contactPhone}` : ''}
                </p>
              </div>
              <Button type="button" variant="ghost" size="sm" onClick={() => setSelected(null)}>
                Chọn lại
              </Button>
            </div>
          ) : (
            <>
              <div className="mt-5">
                <label className={labelClass} htmlFor="school-search">
                  Tìm trường theo tên
                </label>
                <div className="flex flex-wrap items-center gap-2">
                  <input
                    className={`${fieldClass} min-w-[220px] flex-1`}
                    id="school-search"
                    placeholder="Ví dụ: THCS Nguyễn Du..."
                    value={query}
                    onChange={(e) => setQuery(e.target.value)}
                    onKeyDown={(e) => {
                      if (e.key === 'Enter') {
                        e.preventDefault()
                        handleSearch()
                      }
                    }}
                  />
                  <Button
                    type="button"
                    variant="outline"
                    disabled={searching}
                    icon={searching ? <InlineSpinner size={14} /> : <Search size={15} />}
                    onClick={handleSearch}
                  >
                    {searching ? 'Đang tìm...' : 'Tìm'}
                  </Button>
                  <Button
                    type="button"
                    variant="ghost"
                    icon={creatingSchool ? <X size={15} /> : <Plus size={15} />}
                    onClick={() => setCreatingSchool((v) => !v)}
                  >
                    {creatingSchool ? 'Đóng form tạo' : 'Tạo trường mới'}
                  </Button>
                </div>
              </div>

              {searching ? (
                <div
                  className="mt-4 flex items-center justify-center gap-3 rounded-2xl border border-neutral-200 bg-neutral-50 px-4 py-10"
                  role="status"
                  aria-live="polite"
                >
                  <LoaderCircle className="animate-spin text-teal-600" size={28} />
                  <p className="text-sm font-semibold text-neutral-700">Đang tìm trường...</p>
                </div>
              ) : null}

              {!searching && searched && results.length === 0 && !creatingSchool ? (
                <div className="mt-4 rounded-2xl border border-dashed border-neutral-300 bg-neutral-50 px-4 py-8 text-center">
                  <p className="text-base font-semibold text-neutral-900">Không tìm thấy trường</p>
                  <p className="mt-1 text-sm text-neutral-600">
                    Thử từ khóa khác hoặc tạo trường mới cùng người liên hệ.
                  </p>
                  <Button
                    className="mt-4"
                    type="button"
                    size="sm"
                    icon={<Plus size={14} />}
                    onClick={() => setCreatingSchool(true)}
                  >
                    Tạo trường mới
                  </Button>
                </div>
              ) : null}

              {!searching && results.length > 0 ? (
                <div className="mt-4 space-y-2" role="listbox" aria-label="Kết quả tìm trường">
                  <p className="text-sm font-semibold text-neutral-700">
                    {results.length} kết quả
                  </p>
                  {results.map((r) => (
                    <button
                      key={`${r.schoolId}-${r.profileId || 'none'}`}
                      type="button"
                      role="option"
                      aria-selected={false}
                      disabled={!r.profileId}
                      onClick={() => setSelected(r)}
                      className="flex w-full cursor-pointer items-center justify-between gap-3 rounded-xl border border-neutral-200 bg-white px-4 py-3.5 text-left transition hover:border-teal-300 hover:bg-teal-50/40 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-teal-600 disabled:cursor-not-allowed disabled:opacity-60"
                    >
                      <span className="min-w-0">
                        <span className="block text-base font-semibold text-neutral-900">
                          {r.schoolName}
                        </span>
                        <span className="mt-1 block text-sm text-neutral-500">
                          {r.profileId
                            ? `Liên hệ: ${r.contactFullName}${r.contactPhone ? ` · ${r.contactPhone}` : ''}${r.hasAccount ? ' · đã có tài khoản' : ''}`
                            : 'Trường chưa có người liên hệ — báo quản trị viên'}
                        </span>
                      </span>
                      {r.profileId ? (
                        <span className="shrink-0 text-sm font-semibold text-teal-700">Chọn</span>
                      ) : null}
                    </button>
                  ))}
                </div>
              ) : null}

              {creatingSchool ? (
                <div className="mt-4 space-y-4 rounded-2xl border border-dashed border-neutral-300 bg-neutral-50 p-4 sm:p-5">
                  <div className="flex items-center justify-between gap-2">
                    <p className="text-base font-bold text-neutral-900">Tạo trường mới + người liên hệ</p>
                    <button
                      type="button"
                      aria-label="Đóng form tạo trường"
                      className="grid size-9 cursor-pointer place-items-center rounded-lg text-neutral-500 transition hover:bg-white hover:text-neutral-900"
                      onClick={() => setCreatingSchool(false)}
                    >
                      <X size={18} />
                    </button>
                  </div>

                  <div className="grid gap-3 sm:grid-cols-2">
                    <div>
                      <label className={labelClass} htmlFor="ns-name">Tên trường *</label>
                      <input id="ns-name" className={fieldClass} value={newSchool.name} onChange={setNS('name')} />
                    </div>
                    <div>
                      <label className={labelClass} htmlFor="ns-phone">SĐT trường *</label>
                      <input id="ns-phone" className={fieldClass} value={newSchool.phone} onChange={setNS('phone')} />
                    </div>
                    <div className="sm:col-span-2">
                      <label className={labelClass} htmlFor="ns-address">Địa chỉ *</label>
                      <input id="ns-address" className={fieldClass} value={newSchool.addressLine} onChange={setNS('addressLine')} />
                    </div>
                    <div className="sm:col-span-2">
                      <label className={labelClass} htmlFor="ns-email">Email trường</label>
                      <input id="ns-email" type="email" className={fieldClass} value={newSchool.email} onChange={setNS('email')} />
                    </div>
                    <div>
                      <label className={labelClass} htmlFor="ns-contact-name">Họ tên người liên hệ *</label>
                      <input id="ns-contact-name" className={fieldClass} value={newSchool.contactFullName} onChange={setNS('contactFullName')} />
                    </div>
                    <div>
                      <label className={labelClass} htmlFor="ns-contact-title">Chức vụ</label>
                      <input
                        id="ns-contact-title"
                        className={fieldClass}
                        placeholder="Ví dụ: Hiệu phó"
                        value={newSchool.contactPositionTitle}
                        onChange={setNS('contactPositionTitle')}
                      />
                    </div>
                    <div>
                      <label className={labelClass} htmlFor="ns-contact-phone">SĐT người liên hệ *</label>
                      <input id="ns-contact-phone" className={fieldClass} value={newSchool.contactPhone} onChange={setNS('contactPhone')} />
                    </div>
                    <div>
                      <label className={labelClass} htmlFor="ns-contact-email">Email người liên hệ</label>
                      <input id="ns-contact-email" type="email" className={fieldClass} value={newSchool.contactEmail} onChange={setNS('contactEmail')} />
                    </div>
                  </div>

                  {(conflictSchool || duplicateHints.length > 0) && (
                    <div className="rounded-xl border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-950" role="alert">
                      <p className="font-bold">Phát hiện trường có thể trùng</p>
                      <ul className="mt-3 space-y-2">
                        {(duplicateHints.length ? duplicateHints : [conflictSchool]).filter(Boolean).map((dup) => (
                          <li key={dup.schoolId} className="flex items-start justify-between gap-3 rounded-lg bg-white/70 px-3 py-2">
                            <span>
                              <span className="font-semibold">{dup.name}</span>
                              <span className="mt-0.5 block text-xs text-amber-900/80">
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

                  <Button
                    type="button"
                    disabled={creatingSchoolBusy}
                    icon={creatingSchoolBusy ? <InlineSpinner size={14} className="border-t-white" /> : <Plus size={15} />}
                    onClick={handleCreateSchool}
                  >
                    {creatingSchoolBusy ? 'Đang tạo...' : 'Tạo & chọn trường này'}
                  </Button>
                </div>
              ) : null}
            </>
          )}
        </Card>

        {/* Step 2 */}
        <Card className={`!p-6 ${step1Done ? '' : 'opacity-70'}`} aria-disabled={!step1Done}>
          <div className="flex items-start gap-3">
            <span className="grid size-10 shrink-0 place-items-center rounded-xl bg-amber-50 text-amber-700">
              <ClipboardList size={20} />
            </span>
            <div>
              <h2 className="text-lg font-bold text-neutral-900">Bước 2 — Thông tin yêu cầu</h2>
              <p className="mt-1 text-sm leading-6 text-neutral-600">
                Ghi nhận số học sinh, khối lớp và ngày tour theo trao đổi với nhà trường.
              </p>
            </div>
          </div>

          {!step1Done ? (
            <p className="mt-5 rounded-xl border border-dashed border-neutral-300 bg-neutral-50 px-4 py-3 text-sm text-neutral-600">
              Hoàn tất bước 1 trước khi nhập thông tin booking.
            </p>
          ) : null}

            <fieldset disabled={!step1Done || submitting} className="mt-5 grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            <div>
              <label className={labelClass} htmlFor="expected-students">
                <span className="inline-flex items-center gap-1.5">
                  <Users size={14} className="text-neutral-400" />
                  Số học sinh dự kiến *
                </span>
              </label>
              <input
                id="expected-students"
                type="number"
                min={0}
                aria-invalid={Boolean(fieldErrors.expectedStudentCount)}
                onWheel={(e) => e.currentTarget.blur()}
                value={form.expectedStudentCount}
                onChange={(e) => {
                  setForm((p) => ({ ...p, expectedStudentCount: e.target.value }))
                  setFieldErrors((p) => ({ ...p, expectedStudentCount: undefined }))
                }}
                className={fieldClass}
              />
              {fieldErrors.expectedStudentCount ? (
                <p className="mt-1.5 text-sm text-red-600">{fieldErrors.expectedStudentCount}</p>
              ) : null}
            </div>

            <div>
              <label className={labelClass} htmlFor="target-grade">Khối lớp mục tiêu *</label>
              <input
                id="target-grade"
                placeholder="Ví dụ: Khối 3, Lớp 4A..."
                aria-invalid={Boolean(fieldErrors.targetGrade)}
                value={form.targetGrade}
                onChange={(e) => {
                  setForm((p) => ({ ...p, targetGrade: e.target.value }))
                  setFieldErrors((p) => ({ ...p, targetGrade: undefined }))
                }}
                className={fieldClass}
              />
              {fieldErrors.targetGrade ? (
                <p className="mt-1.5 text-sm text-red-600">{fieldErrors.targetGrade}</p>
              ) : null}
            </div>

            <div>
              <label className={labelClass} htmlFor="desired-date">
                <span className="inline-flex items-center gap-1.5">
                  <CalendarDays size={14} className="text-neutral-400" />
                  Ngày tham quan dự kiến *
                </span>
              </label>
              <input
                id="desired-date"
                type="date"
                aria-invalid={Boolean(fieldErrors.desiredTourDate)}
                value={form.desiredTourDate}
                onChange={(e) => {
                  setForm((p) => ({ ...p, desiredTourDate: e.target.value }))
                  setFieldErrors((p) => ({ ...p, desiredTourDate: undefined }))
                }}
                className={fieldClass}
              />
              {fieldErrors.desiredTourDate ? (
                <p className="mt-1.5 text-sm text-red-600">{fieldErrors.desiredTourDate}</p>
              ) : null}
            </div>

            <div className="sm:col-span-2 lg:col-span-3">
              <label className={labelClass} htmlFor="tour-package">
                Gói tour tham khảo (tuỳ chọn)
              </label>
              {packagesLoading ? (
                <div
                  className="flex h-12 items-center gap-2 rounded-xl border border-neutral-200 bg-neutral-50 px-4 text-sm text-neutral-600"
                  role="status"
                >
                  <LoaderCircle className="animate-spin text-teal-600" size={18} />
                  Đang tải danh sách gói tour...
                </div>
              ) : (
                <select
                  id="tour-package"
                  value={form.tourPackageId}
                  onChange={(e) => setForm((p) => ({ ...p, tourPackageId: e.target.value }))}
                  className={fieldClass}
                >
                  <option value="">— Không dùng gói tour có sẵn —</option>
                  {tourPackages.map((pkg) => (
                    <option key={pkg.id} value={pkg.id}>
                      {pkg.name}
                    </option>
                  ))}
                </select>
              )}
              {packagesError ? (
                <p className="mt-1.5 text-sm text-amber-700">{packagesError}</p>
              ) : (
                <p className="mt-1.5 text-sm text-neutral-500">
                  Chọn để lúc tạo đề xuất tự nạp sẵn giá và lịch trình mẫu — vẫn chỉnh sửa được trước khi gửi.
                </p>
              )}
            </div>

            <div className="sm:col-span-2 lg:col-span-3">
              <label className={labelClass} htmlFor="special-requirements">
                Yêu cầu đặc biệt / ghi chú tư vấn
              </label>
              <textarea
                id="special-requirements"
                rows={4}
                placeholder="Ghi lại yêu cầu trường trao đổi qua điện thoại..."
                value={form.specialRequirements}
                onChange={(e) => setForm((p) => ({ ...p, specialRequirements: e.target.value }))}
                className={`${fieldClass} h-auto min-h-[112px] py-3`}
              />
            </div>
          </fieldset>

          <div className="mt-6 flex flex-wrap items-center gap-3 border-t border-neutral-100 pt-5">
            <Button type="submit" disabled={!step1Done || submitting}>
              {submitting ? (
                <>
                  <InlineSpinner size={14} className="border-t-white" />
                  Đang tạo booking...
                </>
              ) : (
                'Tạo booking'
              )}
            </Button>
            <Button to="/sales/bookings" variant="ghost" disabled={submitting}>
              Huỷ
            </Button>
            {submitting ? (
              <span className="text-sm text-neutral-500" role="status">
                Vui lòng không đóng trang trong lúc xử lý.
              </span>
            ) : null}
          </div>
        </Card>
      </form>
    </>
  )
}

export default CreateOfflineBookingPage
