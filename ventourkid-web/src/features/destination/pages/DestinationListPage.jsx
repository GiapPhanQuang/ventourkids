import { useEffect, useMemo, useState } from 'react'
import { Plus } from 'lucide-react'
import { useNavigate } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../shared/components/ui/Button'
import DataTable from '../../../shared/components/ui/DataTable'
import FilterBar, { FilterSelect } from '../../../shared/components/ui/FilterBar'
import PageHeader from '../../../shared/components/ui/PageHeader'
import StatusPill from '../../../shared/components/ui/StatusPill'
import { PERMISSIONS, hasAnyPermission } from '../../auth/accessControl'
import { useAuthStore } from '../../auth/store/authStore'
import { listDestinations } from '../api/destinationApi'

const STATUS_OPTIONS = ['ACTIVE', 'INACTIVE']
const STATUS_LABELS = { ACTIVE: 'Đang hợp tác', INACTIVE: 'Ngừng hợp tác' }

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

  useEffect(() => {
    listDestinations()
      .then(setDestinations)
      .catch((error) => toast.error(error?.message || 'Không tải được danh sách đối tác điểm đến.'))
      .finally(() => setLoading(false))
  }, [])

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

  const columns = [
    {
      key: 'name',
      header: 'Đối tác điểm đến',
      render: (d) => <span className="font-medium text-neutral-900">{d.name}</span>,
    },
    { key: 'address', header: 'Địa chỉ', render: (d) => d.address || '—' },
    {
      key: 'contact',
      header: 'Liên hệ',
      render: (d) =>
        d.contactFullName ? `${d.contactFullName}${d.phone ? ` (${d.phone})` : ''}` : d.phone || '—',
    },
    {
      key: 'status',
      header: 'Trạng thái',
      render: (d) => <StatusPill status={d.status} label={STATUS_LABELS[d.status]} />,
    },
  ]

  if (loading) return null

  return (
    <>
      <PageHeader
        eyebrow="Quản lý danh mục"
        title="Đối tác điểm đến"
        description="Danh sách đối tác điểm đến hợp tác tổ chức trải nghiệm cho học sinh."
        actions={
          canManage ? (
            <Button icon={<Plus size={15} />} onClick={() => navigate('/management/destinations/new')}>
              Thêm đối tác
            </Button>
          ) : undefined
        }
      />
      <FilterBar placeholder="Tìm theo tên đối tác, địa chỉ..." value={search} onChange={setSearch}>
        <FilterSelect label="Trạng thái" options={STATUS_OPTIONS} value={statusFilter} onChange={setStatusFilter} />
      </FilterBar>
      {rows.length > 0 ? (
        <DataTable columns={columns} rows={rows} onRowClick={(d) => navigate(`/management/destinations/${d.id}`)} />
      ) : (
        <p className="text-sm text-neutral-500">Chưa có đối tác điểm đến nào.</p>
      )}
    </>
  )
}

export default DestinationListPage
