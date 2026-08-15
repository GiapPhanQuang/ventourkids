import { useEffect, useMemo, useState } from 'react'
import { Archive, BookOpen, Package, Plus, TrendingUp } from 'lucide-react'
import { useNavigate } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../shared/components/ui/Button'
import FilterBar, { FilterSelect } from '../../../shared/components/ui/FilterBar'
import PageHeader from '../../../shared/components/ui/PageHeader'
import Pagination from '../../../shared/components/ui/Pagination'
import StatusPill from '../../../shared/components/ui/StatusPill'
import { PERMISSIONS, hasAnyPermission } from '../../auth/accessControl'
import { useAuthStore } from '../../auth/store/authStore'
import { listTourPackages } from '../api/tourPackageApi'
import { TOUR_PACKAGE_STATUS_LABELS, TOUR_PACKAGE_STATUS_OPTIONS, formatVnd } from '../constants'

/* ─── Primitives ───────────────────────────────────────────── */

function StatCard({ icon: Icon, label, value, colorClass, bgClass }) {
  return (
    <div className="flex items-center gap-4 rounded-2xl border border-neutral-200 bg-white p-4 shadow-sm transition-shadow hover:shadow-md">
      <div className={`flex h-11 w-11 shrink-0 items-center justify-center rounded-xl ${bgClass}`}>
        <Icon size={20} className={colorClass} />
      </div>
      <div>
        <p className="text-xs font-medium text-neutral-500">{label}</p>
        <p className="mt-0.5 text-2xl font-bold tracking-tight text-neutral-900" data-i18n-ignore="true">
          {value}
        </p>
      </div>
    </div>
  )
}

function SkeletonRow() {
  return (
    <tr className="animate-pulse border-b border-neutral-100 last:border-0">
      {[1, 2, 3, 4, 5, 6].map((i) => (
        <td key={i} className="px-4 py-4 align-middle">
          <div
            className={`h-4 rounded-full bg-neutral-100 ${
              i === 1 ? 'w-48' : i === 2 ? 'w-24' : i === 3 ? 'w-20' : i === 4 ? 'w-28' : i === 5 ? 'w-16' : 'w-20'
            }`}
          />
        </td>
      ))}
    </tr>
  )
}

function PackageAvatar({ name, grade }) {
  const hues = [220, 260, 180, 200, 280, 160, 240, 300, 40]
  const hue = hues[(name?.charCodeAt(0) ?? 0) % hues.length]
  const initials = name
    ?.split(' ')
    .filter(Boolean)
    .slice(-2)
    .map((w) => w[0])
    .join('')
    .toUpperCase() || '?'

  return (
    <div className="flex items-center gap-3">
      <span
        className="inline-flex h-9 w-9 shrink-0 items-center justify-center rounded-xl text-xs font-bold text-white"
        style={{ background: `hsl(${hue} 55% 48%)` }}
      >
        {initials}
      </span>
      <div className="min-w-0">
        <p className="truncate font-semibold text-neutral-900">{name}</p>
        {grade && <p className="text-xs text-neutral-400">{grade}</p>}
      </div>
    </div>
  )
}

// KTBMS-TOURPACKAGE-EDS-002 §4.1 — no single "destination" column (destinations
// are derived, potentially many per package); shows itinerary stop count instead.
function TourPackageListPage() {
  const navigate = useNavigate()
  const user = useAuthStore((state) => state.user)
  const canManage = hasAnyPermission(user, [PERMISSIONS.TOURPACKAGE_MANAGE])

  const [packages, setPackages] = useState([])
  const [loading, setLoading] = useState(true)
  const [search, setSearch] = useState('')
  const [statusFilter, setStatusFilter] = useState('')
  const [currentPage, setCurrentPage] = useState(1)
  const [pageSize, setPageSize] = useState(10)

  useEffect(() => {
    listTourPackages()
      .then(setPackages)
      .catch((error) => toast.error(error?.message || 'Không tải được danh sách gói tour.'))
      .finally(() => setLoading(false))
  }, [])

  useEffect(() => {
    setCurrentPage(1)
  }, [search, statusFilter])

  const rows = useMemo(() => {
    const keyword = search.trim().toLowerCase()
    return packages.filter((p) => {
      const matchesStatus = !statusFilter || p.status === statusFilter
      const matchesSearch = !keyword || p.name?.toLowerCase().includes(keyword)
      return matchesStatus && matchesSearch
    })
  }, [packages, statusFilter, search])

  const totalPages = Math.max(1, Math.ceil(rows.length / pageSize))
  const paginatedRows = useMemo(() => {
    const start = (currentPage - 1) * pageSize
    return rows.slice(start, start + pageSize)
  }, [rows, currentPage, pageSize])

  const stats = useMemo(
    () => ({
      total: packages.length,
      published: packages.filter((p) => p.status === 'PUBLISHED').length,
      draft: packages.filter((p) => p.status === 'DRAFT').length,
      archived: packages.filter((p) => p.status === 'ARCHIVED' || p.status === 'DEACTIVATED').length,
    }),
    [packages],
  )

  const hasFilters = !!search.trim() || !!statusFilter

  return (
    <>
      <PageHeader
        eyebrow="Quản lý danh mục"
        title="Gói tour"
        description="Danh mục gói tour tái sử dụng — publish để hiển thị công khai cho Guest và trường học."
        actions={
          canManage ? (
            <Button icon={<Plus size={15} />} onClick={() => navigate('/management/tour-packages/new')}>
              Thêm gói tour
            </Button>
          ) : undefined
        }
      />

      {/* Stat cards */}
      <div className="mb-6 grid grid-cols-2 gap-4 sm:grid-cols-4">
        <StatCard
          icon={Package}
          label="Tổng gói tour"
          value={loading ? '—' : stats.total}
          colorClass="text-blue-600"
          bgClass="bg-blue-50"
        />
        <StatCard
          icon={TrendingUp}
          label="Đang mở bán"
          value={loading ? '—' : stats.published}
          colorClass="text-emerald-600"
          bgClass="bg-emerald-50"
        />
        <StatCard
          icon={BookOpen}
          label="Bản nháp"
          value={loading ? '—' : stats.draft}
          colorClass="text-amber-600"
          bgClass="bg-amber-50"
        />
        <StatCard
          icon={Archive}
          label="Ngừng / Lưu trữ"
          value={loading ? '—' : stats.archived}
          colorClass="text-neutral-500"
          bgClass="bg-neutral-100"
        />
      </div>

      <FilterBar placeholder="Tìm theo tên gói tour..." value={search} onChange={setSearch}>
        <FilterSelect label="Trạng thái" options={TOUR_PACKAGE_STATUS_OPTIONS} value={statusFilter} onChange={setStatusFilter} />
      </FilterBar>

      {/* Result count badge */}
      {!loading && hasFilters && (
        <p className="mb-3 text-xs text-neutral-500">
          {rows.length === 0
            ? 'Không tìm thấy kết quả'
            : `${rows.length} kết quả${packages.length > rows.length ? ` / ${packages.length}` : ''}`}
        </p>
      )}

      {/* Table */}
      <div className="overflow-x-auto rounded-2xl border border-neutral-200 bg-white shadow-sm">
        <table className="w-full min-w-[720px] text-left text-sm">
          <thead>
            <tr className="border-b border-neutral-200 bg-neutral-50/70">
              <th className="whitespace-nowrap px-4 py-3.5 text-xs font-semibold uppercase tracking-wide text-neutral-400">
                Tên gói tour
              </th>
              <th className="whitespace-nowrap px-4 py-3.5 text-xs font-semibold uppercase tracking-wide text-neutral-400">
                Thời lượng
              </th>
              <th className="whitespace-nowrap px-4 py-3.5 text-xs font-semibold uppercase tracking-wide text-neutral-400">
                Giá / học sinh
              </th>
              <th className="whitespace-nowrap px-4 py-3.5 text-xs font-semibold uppercase tracking-wide text-neutral-400">
                Điểm dừng
              </th>
              <th className="whitespace-nowrap px-4 py-3.5 text-xs font-semibold uppercase tracking-wide text-neutral-400">
                Trạng thái
              </th>
            </tr>
          </thead>
          <tbody>
            {loading ? (
              Array.from({ length: 5 }).map((_, i) => <SkeletonRow key={i} />)
            ) : rows.length === 0 ? (
              <tr>
                <td colSpan={5} className="px-4 py-16 text-center">
                  <div className="flex flex-col items-center gap-3">
                    <div className="flex h-16 w-16 items-center justify-center rounded-2xl bg-neutral-100">
                      <Package size={28} className="text-neutral-400" />
                    </div>
                    <div>
                      <p className="font-semibold text-neutral-700">
                        {hasFilters ? 'Không tìm thấy kết quả' : 'Chưa có gói tour nào'}
                      </p>
                      <p className="mt-1 text-xs text-neutral-400">
                        {hasFilters
                          ? 'Thử thay đổi bộ lọc hoặc từ khoá tìm kiếm.'
                          : canManage
                            ? 'Bắt đầu bằng cách tạo gói tour đầu tiên.'
                            : 'Liên hệ quản trị viên để thêm gói tour.'}
                      </p>
                    </div>
                    {hasFilters && (
                      <button
                        type="button"
                        onClick={() => { setSearch(''); setStatusFilter('') }}
                        className="mt-1 text-xs font-medium text-blue-600 underline-offset-2 hover:underline"
                      >
                        Xóa bộ lọc
                      </button>
                    )}
                  </div>
                </td>
              </tr>
            ) : (
              paginatedRows.map((p) => (
                <tr
                  key={p.id}
                  onClick={() => navigate(`/management/tour-packages/${p.id}`)}
                  className="cursor-pointer border-b border-neutral-100 transition-colors last:border-0 hover:bg-neutral-50/80 active:bg-neutral-100"
                >
                  <td className="px-4 py-3.5 align-middle">
                    <PackageAvatar name={p.name} grade={p.targetGrade} />
                  </td>
                  <td className="px-4 py-3.5 align-middle text-neutral-600">
                    {p.durationDays ? `${p.durationDays} ngày` : <span className="text-neutral-400">—</span>}
                  </td>
                  <td className="px-4 py-3.5 align-middle font-medium text-neutral-800">
                    {formatVnd(p.basePrice)}
                  </td>
                  <td className="px-4 py-3.5 align-middle">
                    <span className="inline-flex items-center gap-1 rounded-full bg-neutral-100 px-2.5 py-0.5 text-xs font-semibold text-neutral-600">
                      {p.itineraryItemCount ?? 0} điểm
                    </span>
                  </td>
                  <td className="px-4 py-3.5 align-middle">
                    <StatusPill status={p.status} label={TOUR_PACKAGE_STATUS_LABELS[p.status]} />
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </div>

      {/* Pagination */}
      {!loading && rows.length > 0 && (
        <Pagination
          currentPage={currentPage}
          totalPages={totalPages}
          onPageChange={setCurrentPage}
          pageSize={pageSize}
          onPageSizeChange={setPageSize}
          totalItems={rows.length}
        />
      )}
    </>
  )
}

export default TourPackageListPage
