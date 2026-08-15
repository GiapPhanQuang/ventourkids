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
import { listTrackers } from '../api/trackerApi'
import { TRACKER_STATUS_LABELS } from '../schemas/trackerSchema'

const STATUS_OPTIONS = ['AVAILABLE', 'IN_USE', 'MAINTENANCE', 'LOST', 'RETIRED']

function TrackerListPage() {
  const navigate = useNavigate()
  const user = useAuthStore((state) => state.user)
  const canManage = hasAnyPermission(user, [PERMISSIONS.TRACKER_MANAGE])

  const [trackers, setTrackers] = useState([])
  const [loading, setLoading] = useState(true)
  const [search, setSearch] = useState('')
  const [statusFilter, setStatusFilter] = useState('')

  useEffect(() => {
    listTrackers()
      .then(setTrackers)
      .catch((error) => toast.error(error?.message || 'Không tải được danh sách thiết bị.'))
      .finally(() => setLoading(false))
  }, [])

  const rows = useMemo(() => {
    const keyword = search.trim().toLowerCase()
    return trackers.filter((t) => {
      const matchesStatus = !statusFilter || t.status === statusFilter
      const matchesSearch = !keyword || t.deviceCode?.toLowerCase().includes(keyword)
      return matchesStatus && matchesSearch
    })
  }, [trackers, statusFilter, search])

  const columns = [
    { key: 'deviceCode', header: 'Mã thiết bị', render: (t) => <span className="font-medium text-neutral-900">{t.deviceCode}</span> },
    { key: 'status', header: 'Trạng thái', render: (t) => <StatusPill status={t.status} label={TRACKER_STATUS_LABELS[t.status]} /> },
  ]

  if (loading) return null

  return (
    <>
      <PageHeader
        eyebrow="Quản lý nguồn lực"
        title="Thiết bị giám sát (Tracker)"
        description="Danh mục thiết bị GPS. Mã thiết bị cũng chính là nội dung mã QR dán trên thiết bị."
        actions={
          canManage ? (
            <Button data-testid="add-tracker" icon={<Plus size={15} />} onClick={() => navigate('/management/trackers/new')}>
              Đăng ký thiết bị
            </Button>
          ) : undefined
        }
      />
      <FilterBar placeholder="Tìm theo mã thiết bị..." value={search} onChange={setSearch}>
        <FilterSelect label="Trạng thái" options={STATUS_OPTIONS} value={statusFilter} onChange={setStatusFilter} />
      </FilterBar>
      {rows.length > 0 ? (
        <DataTable columns={columns} rows={rows} onRowClick={(t) => navigate(`/management/trackers/${t.id}`)} />
      ) : (
        <p className="text-sm text-neutral-500">Chưa có thiết bị nào.</p>
      )}
    </>
  )
}

export default TrackerListPage
