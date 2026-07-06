import { useEffect, useMemo, useState } from 'react'
import { Plus } from 'lucide-react'
import { Link, useNavigate } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../shared/components/ui/Button'
import DataTable from '../../../shared/components/ui/DataTable'
import FilterBar, { FilterSelect } from '../../../shared/components/ui/FilterBar'
import PageHeader from '../../../shared/components/ui/PageHeader'
import StatusPill from '../../../shared/components/ui/StatusPill'
import { PERMISSIONS, hasAnyPermission } from '../../auth/accessControl'
import { useAuthStore } from '../../auth/store/authStore'
import { listDestinations } from '../../destination/api/destinationApi'
import { listActivities } from '../api/activityApi'

const STATUS_OPTIONS = ['ACTIVE', 'INACTIVE']
const STATUS_LABELS = { ACTIVE: 'Đang cung cấp', INACTIVE: 'Ngừng cung cấp' }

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

  useEffect(() => {
    Promise.all([listActivities(), listDestinations()])
      .then(([activityData, destinationData]) => {
        setActivities(activityData)
        setDestinations(destinationData)
      })
      .catch((error) => toast.error(error?.message || 'Không tải được danh sách hoạt động.'))
      .finally(() => setLoading(false))
  }, [])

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

  if (loading) return null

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
      <FilterBar placeholder="Tìm theo tên hoạt động..." value={search} onChange={setSearch}>
        <FilterSelect label="Trạng thái" options={STATUS_OPTIONS} value={statusFilter} onChange={setStatusFilter} />
        <FilterSelect
          label="Điểm đến"
          options={destinations.map((d) => d.name)}
          value={destinationFilter}
          onChange={setDestinationFilter}
        />
      </FilterBar>
      {rows.length > 0 ? (
        <DataTable columns={columns} rows={rows} onRowClick={(a) => navigate(`/management/activities/${a.id}`)} />
      ) : (
        <p className="text-sm text-neutral-500">Chưa có hoạt động nào.</p>
      )}
    </>
  )
}

export default ActivityListPage
