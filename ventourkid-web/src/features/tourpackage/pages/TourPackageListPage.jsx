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
import { listTourPackages } from '../api/tourPackageApi'
import { TOUR_PACKAGE_STATUS_LABELS, TOUR_PACKAGE_STATUS_OPTIONS, formatVnd } from '../constants'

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

  useEffect(() => {
    listTourPackages()
      .then(setPackages)
      .catch((error) => toast.error(error?.message || 'Không tải được danh sách gói tour.'))
      .finally(() => setLoading(false))
  }, [])

  const rows = useMemo(() => {
    const keyword = search.trim().toLowerCase()
    return packages.filter((p) => {
      const matchesStatus = !statusFilter || p.status === statusFilter
      const matchesSearch = !keyword || p.name?.toLowerCase().includes(keyword)
      return matchesStatus && matchesSearch
    })
  }, [packages, statusFilter, search])

  const columns = [
    {
      key: 'name',
      header: 'Tên gói tour',
      render: (p) => <span className="font-medium text-neutral-900">{p.name}</span>,
    },
    { key: 'grade', header: 'Khối lớp', render: (p) => p.targetGrade || '—' },
    { key: 'duration', header: 'Thời lượng', render: (p) => (p.durationDays ? `${p.durationDays} ngày` : '—') },
    { key: 'price', header: 'Giá', render: (p) => formatVnd(p.basePrice) },
    { key: 'stops', header: 'Số điểm dừng', render: (p) => p.itineraryItemCount ?? 0 },
    {
      key: 'status',
      header: 'Trạng thái',
      render: (p) => <StatusPill status={p.status} label={TOUR_PACKAGE_STATUS_LABELS[p.status]} />,
    },
  ]

  if (loading) return null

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
      <FilterBar placeholder="Tìm theo tên gói tour..." value={search} onChange={setSearch}>
        <FilterSelect label="Trạng thái" options={TOUR_PACKAGE_STATUS_OPTIONS} value={statusFilter} onChange={setStatusFilter} />
      </FilterBar>
      {rows.length > 0 ? (
        <DataTable columns={columns} rows={rows} onRowClick={(p) => navigate(`/management/tour-packages/${p.id}`)} />
      ) : (
        <p className="text-sm text-neutral-500">Chưa có gói tour nào.</p>
      )}
    </>
  )
}

export default TourPackageListPage
