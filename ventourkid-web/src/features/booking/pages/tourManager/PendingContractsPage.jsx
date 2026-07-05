import { useEffect, useState } from 'react'
import { FileCheck2 } from 'lucide-react'
import { useNavigate } from 'react-router-dom'
import { toast } from 'sonner'

import DataTable from '../../../../shared/components/ui/DataTable'
import EmptyState from '../../../../shared/components/ui/EmptyState'
import FilterBar from '../../../../shared/components/ui/FilterBar'
import PageHeader from '../../../../shared/components/ui/PageHeader'
import StatusPill from '../../../../shared/components/ui/StatusPill'
import { listContracts } from '../../api/bookingApi'

function PendingContractsPage() {
  const navigate = useNavigate()
  const [contracts, setContracts] = useState([])
  const [loading, setLoading] = useState(true)
  const [search, setSearch] = useState('')

  useEffect(() => {
    // Lọc theo Contract.status='SUBMITTED' — KHÔNG dùng Booking.status='CONTRACT_UPLOADED'
    // (2 enum độc lập, xem ADR-04 / EDS-004 §4.1 gap đã ghi nhận).
    listContracts('SUBMITTED')
      .then(setContracts)
      .catch((error) => toast.error(error?.message || 'Không tải được danh sách hợp đồng.'))
      .finally(() => setLoading(false))
  }, [])

  const rows = contracts.filter((c) => !search || c.id.toLowerCase().includes(search.toLowerCase()))

  const columns = [
    { key: 'id', header: 'Mã hợp đồng', render: (c) => <span className="font-medium text-neutral-900">{c.id}</span> },
    { key: 'status', header: 'Trạng thái', render: (c) => <StatusPill status={c.status} /> },
    {
      key: 'submittedAt',
      header: 'Ngày gửi duyệt',
      render: (c) => (c.submittedAt ? new Date(c.submittedAt).toLocaleDateString('vi-VN') : '—'),
    },
  ]

  if (loading) return null

  return (
    <>
      <PageHeader
        eyebrow="Tour Manager"
        title="Pending Contracts"
        description="Danh sách hợp đồng đã upload, đang chờ Tour Manager duyệt (BR-12)."
      />
      <FilterBar placeholder="Tìm theo mã hợp đồng..." value={search} onChange={setSearch} />
      {rows.length === 0 ? (
        <EmptyState
          icon={FileCheck2}
          title="Không có hợp đồng nào chờ duyệt"
          description="Tất cả hợp đồng đã được xử lý. Hợp đồng mới upload từ Sales Staff sẽ xuất hiện tại đây."
        />
      ) : (
        <DataTable columns={columns} rows={rows} onRowClick={(c) => navigate(`/tour-manager/contracts/${c.id}/review`)} />
      )}
    </>
  )
}

export default PendingContractsPage
