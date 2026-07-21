import { useEffect, useMemo, useState } from 'react'
import { Plus } from 'lucide-react'
import { useNavigate } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../shared/components/ui/Button'
import DataTable from '../../../shared/components/ui/DataTable'
import FilterBar from '../../../shared/components/ui/FilterBar'
import PageHeader from '../../../shared/components/ui/PageHeader'
import { PERMISSIONS, hasAnyPermission } from '../../auth/accessControl'
import { useAuthStore } from '../../auth/store/authStore'
import { listVehicleTypes } from '../api/vehicleTypeApi'

const priceFormatter = new Intl.NumberFormat('vi-VN')

function VehicleTypeListPage() {
  const navigate = useNavigate()
  const user = useAuthStore((state) => state.user)
  const canManage = hasAnyPermission(user, [PERMISSIONS.VEHICLE_MANAGE])

  const [types, setTypes] = useState([])
  const [loading, setLoading] = useState(true)
  const [search, setSearch] = useState('')

  useEffect(() => {
    listVehicleTypes()
      .then(setTypes)
      .catch((error) => toast.error(error?.message || 'Không tải được danh sách loại xe.'))
      .finally(() => setLoading(false))
  }, [])

  const rows = useMemo(() => {
    const keyword = search.trim().toLowerCase()
    return types.filter((t) => !keyword || t.name?.toLowerCase().includes(keyword))
  }, [types, search])

  const columns = [
    { key: 'name', header: 'Loại xe', render: (t) => <span className="font-medium text-neutral-900">{t.name}</span> },
    { key: 'capacity', header: 'Sức chứa', render: (t) => `${t.capacity} chỗ` },
    {
      key: 'lastUpdatedPrice',
      header: 'Giá tham khảo thị trường',
      render: (t) => (t.lastUpdatedPrice != null ? `${priceFormatter.format(t.lastUpdatedPrice)} đ` : '—'),
    },
  ]

  if (loading) return null

  return (
    <>
      <PageHeader
        eyebrow="Quản lý nguồn lực"
        title="Loại xe"
        description="Danh mục loại phương tiện với sức chứa — căn cứ tính số xe cần cho mỗi tour. Giá chỉ mang tính tham khảo thị trường chung, không đại diện giá hợp đồng của một nhà xe cụ thể."
        actions={
          canManage ? (
            <Button icon={<Plus size={15} />} onClick={() => navigate('/management/vehicle-types/new')}>
              Thêm loại xe
            </Button>
          ) : undefined
        }
      />
      <FilterBar placeholder="Tìm theo tên loại xe..." value={search} onChange={setSearch} />
      {rows.length > 0 ? (
        <DataTable columns={columns} rows={rows} onRowClick={(t) => navigate(`/management/vehicle-types/${t.id}`)} />
      ) : (
        <p className="text-sm text-neutral-500">Chưa có loại xe nào.</p>
      )}
    </>
  )
}

export default VehicleTypeListPage
