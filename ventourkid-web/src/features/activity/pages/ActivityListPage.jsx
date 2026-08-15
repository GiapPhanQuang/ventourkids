import { useEffect, useMemo, useState } from 'react'
import { Activity, Plus, TrendingUp, XCircle } from 'lucide-react'
import { Link, useNavigate } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../shared/components/ui/Button'
import DataTable from '../../../shared/components/ui/DataTable'
import FilterBar, { FilterSelect } from '../../../shared/components/ui/FilterBar'
import PageHeader from '../../../shared/components/ui/PageHeader'
import Pagination from '../../../shared/components/ui/Pagination'
import StatusPill from '../../../shared/components/ui/StatusPill'
import { PERMISSIONS, hasAnyPermission } from '../../auth/accessControl'
import { useAuthStore } from '../../auth/store/authStore'
import { listDestinations } from '../../destination/api/destinationApi'
import { listActivities } from '../api/activityApi'

const STATUS_OPTIONS = ['ACTIVE', 'INACTIVE']
const STATUS_LABELS = { ACTIVE: 'Đang cung cấp', INACTIVE: 'Ngừng cung cấp' }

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

// KTBMS-ACTIVITY-EDS-002 §4.1 — destination filter deliberately lists ALL
// destinations (any status) so staff can inspect activities under an INACTIVE
// destination too.
function ActivityListPage() {
  const navigate = useNavigate()
  const user = useAuthStore((state) => state.user)
  const canManage = hasAnyPermission(user, [PERMISSIONS.ACTIVITY_MANAGE])

  const [activities, setActivities] = useState([])
  const [destinations, setDestinations] = useState([])
  const [loading, setLoading] = useState(true)
  const [search, setSearch] = useState('')
  const [statusFilter, setStatusFilter] = useState('')
  const [destinationFilter, setDestinationFilter] = useState('')
  const [currentPage, setCurrentPage] = useState(1)
  const [pageSize, setPageSize] = useState(10)

  useEffect(() => {
    Promise.all([listActivities(), listDestinations()])
      .then(([activityData, destinationData]) => {
        setActivities(Array.isArray(activityData) ? activityData : [])
        setDestinations(Array.isArray(destinationData) ? destinationData : [])
      })
      .catch((error) => toast.error(error?.message || 'Không tải được danh sách hoạt động.'))
      .finally(() => setLoading(false))
  }, [])

  useEffect(() => {
    setCurrentPage(1)
  }, [search, statusFilter, destinationFilter])

  const destinationNameById = useMemo(
    () => Object.fromEntries(destinations.map((d) => [d.id, d.name])),
    [destinations],
  )

  const rows = useMemo(() => {
    const keyword = search.trim().toLowerCase()
    return activities.filter((a) => {
      const matchesStatus = !statusFilter || a.status === statusFilter
      const matchesDestination =
        !destinationFilter || destinationNameById[a.destinationId] === destinationFilter
      const matchesSearch = !keyword || a.name?.toLowerCase().includes(keyword)
      return matchesStatus && matchesDestination && matchesSearch
    })
  }, [activities, statusFilter, destinationFilter, search, destinationNameById])

  const totalPages = Math.max(1, Math.ceil(rows.length / pageSize))
  const paginatedRows = useMemo(() => {
    const start = (currentPage - 1) * pageSize
    return rows.slice(start, start + pageSize)
  }, [rows, currentPage, pageSize])

  const stats = useMemo(
    () => ({
      total: activities.length,
      active: activities.filter((a) => a.status === 'ACTIVE').length,
      inactive: activities.filter((a) => a.status === 'INACTIVE').length,
    }),
    [activities],
  )

  const columns = [
    {
      key: 'name',
      header: 'Tên hoạt động',
      render: (a) => <span className="font-medium text-neutral-900">{a.name}</span>,
    },
    {
      key: 'destination',
      header: 'Điểm đến',
      render: (a) => (
        <Link
          to={`/management/destinations/${a.destinationId}`}
          className="text-neutral-600 underline-offset-2 hover:underline"
          onClick={(event) => event.stopPropagation()}
        >
          {a.destinationName}
        </Link>
      ),
    },
    {
      key: 'status',
      header: 'Trạng thái',
      render: (a) => <StatusPill status={a.status} label={STATUS_LABELS[a.status]} />,
    },
  ]

  return (
    <>
      <PageHeader
        eyebrow="Quản lý danh mục"
        title="Hoạt động trải nghiệm"
        description="Danh mục hoạt động trải nghiệm gắn với các điểm đến, dùng để lắp ráp gói tour."
        actions={
          canManage ? (
            <Button icon={<Plus size={15} />} onClick={() => navigate('/management/activities/new')}>
              Thêm hoạt động
            </Button>
          ) : undefined
        }
      />

      <div className="mb-6 grid grid-cols-1 gap-4 sm:grid-cols-3">
        <StatCard
          icon={Activity}
          label="Tổng hoạt động"
          value={loading ? '—' : stats.total}
          colorClass="text-blue-600"
          bgClass="bg-blue-50"
        />
        <StatCard
          icon={TrendingUp}
          label="Đang cung cấp"
          value={loading ? '—' : stats.active}
          colorClass="text-emerald-600"
          bgClass="bg-emerald-50"
        />
        <StatCard
          icon={XCircle}
          label="Ngừng cung cấp"
          value={loading ? '—' : stats.inactive}
          colorClass="text-neutral-500"
          bgClass="bg-neutral-100"
        />
      </div>

      <FilterBar placeholder="Tìm theo tên hoạt động..." value={search} onChange={setSearch}>
        <FilterSelect label="Trạng thái" options={STATUS_OPTIONS} value={statusFilter} onChange={setStatusFilter} />
        <FilterSelect
          label="Điểm đến"
          options={destinations.map((d) => d.name)}
          value={destinationFilter}
          onChange={setDestinationFilter}
        />
      </FilterBar>
      {loading ? (
        <p className="text-sm text-neutral-500">Đang tải...</p>
      ) : rows.length > 0 ? (
        <>
          <DataTable columns={columns} rows={paginatedRows} onRowClick={(a) => navigate(`/management/activities/${a.id}`)} />
          <Pagination
            currentPage={currentPage}
            totalPages={totalPages}
            onPageChange={setCurrentPage}
            pageSize={pageSize}
            onPageSizeChange={setPageSize}
            totalItems={rows.length}
          />
        </>
      ) : (
        <p className="text-sm text-neutral-500">Chưa có hoạt động nào.</p>
      )}
    </>
  )
}

export default ActivityListPage
