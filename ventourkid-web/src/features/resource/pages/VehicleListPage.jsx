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
import { listVehicles } from '../api/vehicleApi'

const STATUS_OPTIONS = ['ACTIVE', 'INACTIVE']
const STATUS_LABELS = { ACTIVE: 'Đang sử dụng', INACTIVE: 'Ngừng sử dụng' }

function VehicleListPage() {
  const navigate = useNavigate()
  const user = useAuthStore((state) => state.user)
  const canManage = hasAnyPermission(user, [PERMISSIONS.VEHICLE_MANAGE])

  const [vehicles, setVehicles] = useState([])
  const [loading, setLoading] = useState(true)
  const [search, setSearch] = useState('')
  const [statusFilter, setStatusFilter] = useState('')
  const [providerFilter, setProviderFilter] = useState('')

  useEffect(() => {
    listVehicles()
      .then(setVehicles)
      .catch((error) => toast.error(error?.message || 'Không tải được danh sách xe.'))
      .finally(() => setLoading(false))
  }, [])

  const providersList = useMemo(() => {
    const map = new Map()
    vehicles.forEach((v) => {
      if (v.providerId && !map.has(v.providerId)) {
        map.set(v.providerId, { id: v.providerId, name: v.providerName || `Nhà xe ${v.providerId.slice(0, 8)}` })
      }
    })
    return Array.from(map.values())
  }, [vehicles])

  const rows = useMemo(() => {
    const keyword = search.trim().toLowerCase()
    return vehicles.filter((v) => {
      const matchesStatus = !statusFilter || v.status === statusFilter
      const matchesProvider = !providerFilter || v.providerId === providerFilter
      const matchesSearch = !keyword || v.plateNumber?.toLowerCase().includes(keyword)
      return matchesStatus && matchesProvider && matchesSearch
    })
  }, [vehicles, statusFilter, providerFilter, search])

  const columns = [
    { key: 'plateNumber', header: 'Biển số', render: (v) => <span className="font-medium text-neutral-900">{v.plateNumber}</span> },
    { key: 'vehicleTypeName', header: 'Loại xe', render: (v) => v.vehicleTypeName },
    { key: 'capacity', header: 'Sức chứa', render: (v) => (v.capacity != null ? `${v.capacity} chỗ` : '—') },
    { key: 'providerName', header: 'Nhà xe', render: (v) => <span className="text-neutral-600">{v.providerName}</span> },
    { key: 'status', header: 'Trạng thái', render: (v) => <StatusPill status={v.status} label={STATUS_LABELS[v.status]} /> },
  ]

  if (loading) return null

  return (
    <>
      <PageHeader
        eyebrow="Quản lý nguồn lực"
        title="Xe"
        description="Danh mục phương tiện thuộc các nhà xe đối tác (không gồm tài xế — dữ liệu theo chuyến)."
        actions={
          canManage ? (
            <Button data-testid="add-vehicle" icon={<Plus size={15} />} onClick={() => navigate('/management/vehicles/new')}>
              Thêm xe
            </Button>
          ) : null
        }
      />
      <FilterBar placeholder="Tìm theo biển số..." value={search} onChange={setSearch}>
        <FilterSelect label="Trạng thái" options={STATUS_OPTIONS} value={statusFilter} onChange={setStatusFilter} />
        <div className="flex items-center gap-2">
          <span className="text-xs text-neutral-500 font-medium">Nhà xe:</span>
          <select
            className="h-9 rounded-lg border border-neutral-200 bg-white px-3 text-xs text-neutral-900 outline-none focus:border-blue-500"
            value={providerFilter}
            onChange={(e) => setProviderFilter(e.target.value)}
          >
            <option value="">Tất cả nhà xe</option>
            {providersList.map((p) => (
              <option key={p.id} value={p.id}>
                {p.name} (ID: {p.id.slice(0, 6)}…)
              </option>
            ))}
          </select>
        </div>
      </FilterBar>
      {rows.length > 0 ? (
        <DataTable columns={columns} rows={rows} onRowClick={(v) => navigate(`/management/vehicles/${v.id}`)} />
      ) : (
        <p className="text-sm text-neutral-500">Chưa có xe nào.</p>
      )}
    </>
  )
}

export default VehicleListPage
