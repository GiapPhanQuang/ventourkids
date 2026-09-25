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
import { listTourGuides } from '../api/tourGuideApi'
import { displayPersonName } from '../../roster/constants'

const STATUS_OPTIONS = ['ACTIVE', 'INACTIVE']
const STATUS_LABELS = { ACTIVE: 'Đang hoạt động', INACTIVE: 'Ngừng hoạt động' }

function TourGuideListPage() {
  const navigate = useNavigate()
  const user = useAuthStore((state) => state.user)
  const canManage = hasAnyPermission(user, [PERMISSIONS.TOURGUIDE_MANAGE])

  const [guides, setGuides] = useState([])
  const [loading, setLoading] = useState(true)
  const [search, setSearch] = useState('')
  const [statusFilter, setStatusFilter] = useState('')

  useEffect(() => {
    listTourGuides()
      .then(setGuides)
      .catch((error) => toast.error(error?.message || 'Không tải được danh sách hướng dẫn viên.'))
      .finally(() => setLoading(false))
  }, [])

  const rows = useMemo(() => {
    const keyword = search.trim().toLowerCase()
    return guides.filter((g) => {
      const matchesStatus = !statusFilter || g.status === statusFilter
      const matchesSearch =
        !keyword ||
        displayPersonName(g.fullName, g.fullNameMasked, '').toLowerCase().includes(keyword) ||
        g.guideCode?.toLowerCase().includes(keyword)
      return matchesStatus && matchesSearch
    })
  }, [guides, statusFilter, search])

  const columns = [
    { key: 'guideCode', header: 'Mã HDV', render: (g) => <span className="font-medium text-neutral-900">{g.guideCode}</span> },
    { key: 'fullName', header: 'Họ tên', render: (g) => displayPersonName(g.fullName, g.fullNameMasked) },
    { key: 'email', header: 'Email', render: (g) => <span className="text-neutral-600">{g.email}</span> },
    { key: 'phoneNumber', header: 'Số điện thoại', render: (g) => g.phoneNumber || '—' },
    { key: 'status', header: 'Trạng thái', render: (g) => <StatusPill status={g.status} label={STATUS_LABELS[g.status]} /> },
  ]

  if (loading) return null

  return (
    <>
      <PageHeader
        eyebrow="Quản lý nguồn lực"
        title="Hướng dẫn viên"
        description="Đăng ký và quản lý hồ sơ hướng dẫn viên đã có tài khoản với vai trò TOUR_GUIDE."
        actions={
          canManage ? (
            <Button icon={<Plus size={15} />} onClick={() => navigate('/management/tour-guides/new')}>
              Đăng ký hướng dẫn viên
            </Button>
          ) : undefined
        }
      />
      <FilterBar placeholder="Tìm theo tên hoặc mã HDV..." value={search} onChange={setSearch}>
        <FilterSelect label="Trạng thái" options={STATUS_OPTIONS} value={statusFilter} onChange={setStatusFilter} />
      </FilterBar>
      {rows.length > 0 ? (
        <DataTable columns={columns} rows={rows} onRowClick={(g) => navigate(`/management/tour-guides/${g.id}`)} />
      ) : (
        <p className="text-sm text-neutral-500">Chưa có hướng dẫn viên nào.</p>
      )}
    </>
  )
}

export default TourGuideListPage
