import { useEffect, useMemo, useState } from 'react'
import { Building2, MapPin, Plus, TrendingUp, Users, XCircle } from 'lucide-react'
import { useNavigate } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../shared/components/ui/Button'
import FilterBar, { FilterSelect } from '../../../shared/components/ui/FilterBar'
import PageHeader from '../../../shared/components/ui/PageHeader'
import Pagination from '../../../shared/components/ui/Pagination'
import StatusPill from '../../../shared/components/ui/StatusPill'
import { PERMISSIONS, hasAnyPermission } from '../../auth/accessControl'
import { useAuthStore } from '../../auth/store/authStore'
import { listDestinations } from '../api/destinationApi'

const STATUS_OPTIONS = ['ACTIVE', 'INACTIVE']
const STATUS_LABELS = { ACTIVE: 'Đang hợp tác', INACTIVE: 'Ngừng hợp tác' }

function StatCard({ icon: Icon, label, value, colorClass, bgClass }) {
  return (
    <div className={`flex items-center gap-4 rounded-2xl border border-neutral-200 bg-white p-4 shadow-sm transition-shadow hover:shadow-md`}>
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
    <tr className="border-b border-neutral-100 last:border-0 animate-pulse">
      {[1, 2, 3, 4].map((i) => (
        <td key={i} className="px-4 py-4 align-middle">
          <div className={`h-4 rounded-full bg-neutral-100 ${i === 1 ? 'w-48' : i === 2 ? 'w-36' : i === 3 ? 'w-28' : 'w-20'}`} />
        </td>
      ))}
    </tr>
  )
}

function DestinationAvatar({ name }) {
  const initials = name
    ?.split(' ')
    .filter(Boolean)
    .slice(-2)
    .map((w) => w[0])
    .join('')
    .toUpperCase() || '?'

  const hues = [220, 260, 180, 200, 280, 160, 240]
  const hue = hues[(name?.charCodeAt(0) ?? 0) % hues.length]

  return (
    <span
      className="inline-flex h-9 w-9 shrink-0 items-center justify-center rounded-xl text-xs font-bold text-white"
      style={{ background: `hsl(${hue} 55% 48%)` }}
    >
      {initials}
    </span>
  )
}

// KTBMS-DESTINATION-EDS-002 §4.1 — no "active tours" column (Activity/TourPackage
// counters are a future addition, see Gaps G2).
function DestinationListPage() {
  const navigate = useNavigate()
  const user = useAuthStore((state) => state.user)
  const canManage = hasAnyPermission(user, [PERMISSIONS.DESTINATION_MANAGE])

  const [destinations, setDestinations] = useState([])
  const [loading, setLoading] = useState(true)
  const [search, setSearch] = useState('')
  const [statusFilter, setStatusFilter] = useState('')
  const [currentPage, setCurrentPage] = useState(1)
  const [pageSize, setPageSize] = useState(10)

  useEffect(() => {
    listDestinations()
      .then(setDestinations)
      .catch((error) => toast.error(error?.message || 'Không tải được danh sách đối tác điểm đến.'))
      .finally(() => setLoading(false))
  }, [])

  useEffect(() => {
    setCurrentPage(1)
  }, [search, statusFilter])

  const rows = useMemo(() => {
    const keyword = search.trim().toLowerCase()
    return destinations.filter((d) => {
      const matchesStatus = !statusFilter || d.status === statusFilter
      const matchesSearch =
        !keyword ||
        d.name?.toLowerCase().includes(keyword) ||
        d.address?.toLowerCase().includes(keyword)
      return matchesStatus && matchesSearch
    })
  }, [destinations, statusFilter, search])

  const totalPages = Math.max(1, Math.ceil(rows.length / pageSize))
  const paginatedRows = useMemo(() => {
    const start = (currentPage - 1) * pageSize
    return rows.slice(start, start + pageSize)
  }, [rows, currentPage, pageSize])

  const stats = useMemo(
    () => ({
      total: destinations.length,
      active: destinations.filter((d) => d.status === 'ACTIVE').length,
      inactive: destinations.filter((d) => d.status === 'INACTIVE').length,
    }),
    [destinations],
  )

  const hasFilters = !!search.trim() || !!statusFilter

  return (
    <>
      <PageHeader
        eyebrow="Quản lý danh mục"
        title="Đối tác điểm đến"
        description="Danh sách đối tác điểm đến hợp tác tổ chức trải nghiệm cho học sinh."
        crumbs={[
          { label: 'Danh mục tour', to: '/management/destinations' },
          { label: 'Đối tác điểm đến' },
        ]}
        actions={
          canManage ? (
            <Button icon={<Plus size={15} />} onClick={() => navigate('/management/destinations/new')}>
              Thêm đối tác
            </Button>
          ) : undefined
        }
      />

      {/* Stat cards */}
      <div className="mb-6 grid grid-cols-1 gap-4 sm:grid-cols-3">
        <StatCard
          icon={Building2}
          label="Tổng đối tác"
          value={loading ? '—' : stats.total}
          colorClass="text-blue-600"
          bgClass="bg-blue-50"
        />
        <StatCard
          icon={TrendingUp}
          label="Đang hợp tác"
          value={loading ? '—' : stats.active}
          colorClass="text-emerald-600"
          bgClass="bg-emerald-50"
        />
        <StatCard
          icon={XCircle}
          label="Ngừng hợp tác"
          value={loading ? '—' : stats.inactive}
          colorClass="text-neutral-500"
          bgClass="bg-neutral-100"
        />
      </div>

      <FilterBar placeholder="Tìm theo tên đối tác, địa chỉ..." value={search} onChange={setSearch}>
        <FilterSelect label="Trạng thái" options={STATUS_OPTIONS} value={statusFilter} onChange={setStatusFilter} />
      </FilterBar>

      {/* Result count badge */}
      {!loading && hasFilters && (
        <p className="mb-3 text-xs text-neutral-500">
          {rows.length === 0
            ? 'Không tìm thấy kết quả'
            : `${rows.length} kết quả${destinations.length > rows.length ? ` / ${destinations.length}` : ''}`}
        </p>
      )}

      {/* Table */}
      <div className="overflow-x-auto rounded-2xl border border-neutral-200 bg-white shadow-sm">
        <table className="w-full min-w-[640px] text-left text-sm">
          <thead>
            <tr className="border-b border-neutral-200 bg-neutral-50/70">
              <th className="whitespace-nowrap px-4 py-3.5 text-xs font-semibold uppercase tracking-wide text-neutral-400">
                Đối tác điểm đến
              </th>
              <th className="whitespace-nowrap px-4 py-3.5 text-xs font-semibold uppercase tracking-wide text-neutral-400">
                Địa chỉ
              </th>
              <th className="whitespace-nowrap px-4 py-3.5 text-xs font-semibold uppercase tracking-wide text-neutral-400">
                Liên hệ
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
                <td colSpan={4} className="px-4 py-16 text-center">
                  <div className="flex flex-col items-center gap-3">
                    <div className="flex h-16 w-16 items-center justify-center rounded-2xl bg-neutral-100">
                      <MapPin size={28} className="text-neutral-400" />
                    </div>
                    <div>
                      <p className="font-semibold text-neutral-700">
                        {hasFilters ? 'Không tìm thấy kết quả' : 'Chưa có đối tác điểm đến nào'}
                      </p>
                      <p className="mt-1 text-xs text-neutral-400">
                        {hasFilters
                          ? 'Thử thay đổi bộ lọc hoặc từ khoá tìm kiếm.'
                          : canManage
                            ? 'Bắt đầu bằng cách thêm đối tác điểm đến đầu tiên.'
                            : 'Liên hệ quản trị viên để thêm đối tác.'}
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
              paginatedRows.map((d) => (
                <tr
                  key={d.id}
                  onClick={() => navigate(`/management/destinations/${d.id}`)}
                  className="cursor-pointer border-b border-neutral-100 transition-colors last:border-0 hover:bg-neutral-50/80 active:bg-neutral-100"
                >
                  <td className="px-4 py-3.5 align-middle">
                    <div className="flex items-center gap-3">
                      <DestinationAvatar name={d.name} />
                      <span className="font-semibold text-neutral-900">{d.name}</span>
                    </div>
                  </td>
                  <td className="px-4 py-3.5 align-middle">
                    <span className="flex items-center gap-1.5 text-neutral-600">
                      {d.address ? (
                        <>
                          <MapPin size={13} className="shrink-0 text-neutral-400" />
                          <span className="line-clamp-1">{d.address}</span>
                        </>
                      ) : (
                        <span className="text-neutral-400">—</span>
                      )}
                    </span>
                  </td>
                  <td className="px-4 py-3.5 align-middle text-neutral-600">
                    {d.contactFullName ? (
                      <span className="flex items-center gap-1.5">
                        <Users size={13} className="shrink-0 text-neutral-400" />
                        {d.contactFullName}
                        {d.phone && <span className="text-neutral-400">· {d.phone}</span>}
                      </span>
                    ) : d.phone ? (
                      d.phone
                    ) : (
                      <span className="text-neutral-400">—</span>
                    )}
                  </td>
                  <td className="px-4 py-3.5 align-middle">
                    <StatusPill status={d.status} label={STATUS_LABELS[d.status]} />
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

export default DestinationListPage
