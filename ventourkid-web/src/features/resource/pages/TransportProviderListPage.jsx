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
import { listTransportProviders } from '../api/transportProviderApi'

const STATUS_OPTIONS = ['ACTIVE', 'INACTIVE']
const STATUS_LABELS = { ACTIVE: 'Đang hợp tác', INACTIVE: 'Ngừng hợp tác' }

function TransportProviderListPage() {
  const navigate = useNavigate()
  const user = useAuthStore((state) => state.user)
  const canManage = hasAnyPermission(user, [PERMISSIONS.TRANSPORT_PROVIDER_MANAGE])

  const [providers, setProviders] = useState([])
  const [loading, setLoading] = useState(true)
  const [search, setSearch] = useState('')
  const [statusFilter, setStatusFilter] = useState('')

  useEffect(() => {
    listTransportProviders()
      .then(setProviders)
      .catch((error) => toast.error(error?.message || 'Không tải được danh sách nhà xe.'))
      .finally(() => setLoading(false))
  }, [])

  const rows = useMemo(() => {
    const keyword = search.trim().toLowerCase()
    return providers.filter((p) => {
      const matchesStatus = !statusFilter || p.status === statusFilter
      const matchesSearch = !keyword || p.name?.toLowerCase().includes(keyword)
      return matchesStatus && matchesSearch
    })
  }, [providers, statusFilter, search])

  const columns = [
    { key: 'name', header: 'Nhà xe', render: (p) => <span className="font-medium text-neutral-900">{p.name}</span> },
    { key: 'contactPersonFullName', header: 'Người liên hệ', render: (p) => p.contactPersonFullName || '—' },
    { key: 'contact', header: 'Liên hệ', render: (p) => <span className="text-neutral-600">{p.contact || '—'}</span> },
    { key: 'status', header: 'Trạng thái', render: (p) => <StatusPill status={p.status} label={STATUS_LABELS[p.status]} /> },
  ]

  if (loading) return null

  return (
    <>
      <PageHeader
        eyebrow="Quản lý nguồn lực"
        title="Nhà xe đối tác"
        description="Danh mục nhà cung cấp phương tiện vận chuyển. Không xoá cứng — dùng trạng thái ngừng hợp tác."
        actions={
          canManage ? (
            <Button icon={<Plus size={15} />} onClick={() => navigate('/management/transport-providers/new')}>
              Thêm nhà xe
            </Button>
          ) : undefined
        }
      />
      <FilterBar placeholder="Tìm theo tên nhà xe..." value={search} onChange={setSearch}>
        <FilterSelect label="Trạng thái" options={STATUS_OPTIONS} value={statusFilter} onChange={setStatusFilter} />
      </FilterBar>
      {rows.length > 0 ? (
        <DataTable columns={columns} rows={rows} onRowClick={(p) => navigate(`/management/transport-providers/${p.id}`)} />
      ) : (
        <p className="text-sm text-neutral-500">Chưa có nhà xe nào.</p>
      )}
    </>
  )
}

export default TransportProviderListPage
