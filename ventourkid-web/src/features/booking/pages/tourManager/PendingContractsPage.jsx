import { useEffect, useState } from 'react'
import { FileCheck2, School, Users } from 'lucide-react'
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

  const reload = () => {
    // Vòng đời mới (ADR-ALT-02): duyệt NỘI DUNG trước khi ký — hàng chờ là PENDING_REVIEW
    // (hợp đồng lệch mẫu chuẩn / vượt ngưỡng giá trị / kênh trường-chưa-dùng-hệ-thống).
    listContracts('PENDING_REVIEW')
      .then(setContracts)
      .catch((error) => toast.error(error?.message || 'Không tải được danh sách hợp đồng.'))
      .finally(() => setLoading(false))
  }

  useEffect(reload, [])

  const normalizedSearch = search.trim().toLowerCase()
  const rows = contracts.filter((contract) => {
    if (!normalizedSearch) return true
    return [contract.schoolName, contract.tourSummary, contract.desiredTourDate, contract.id]
      .filter(Boolean)
      .some((value) => value.toLowerCase().includes(normalizedSearch))
  })

  const formatMoney = (value) => `${Number(value || 0).toLocaleString('vi-VN')} đ`

  const columns = [
    {
      key: 'tour',
      header: 'Chuyến đi',
      render: (c) => (
        <div className="min-w-60">
          <p className="font-semibold text-neutral-900">{c.tourSummary || 'Lịch trình tour đang cập nhật'}</p>
          <p className="mt-0.5 flex items-center gap-1 text-xs text-neutral-400">
            <School size={12} /> {c.schoolName || 'Trường đang cập nhật'}
          </p>
        </div>
      ),
    },
    {
      key: 'tourInfo',
      header: 'Quy mô & giá trị',
      render: (c) => (
        <div className="text-sm">
          <p className="flex items-center gap-1 text-neutral-700"><Users size={13} /> {c.numberOfStudents || 0} học sinh</p>
          <p className="mt-0.5 font-medium text-neutral-900">{formatMoney(c.totalValue)}</p>
        </div>
      ),
    },
    {
      key: 'desiredTourDate',
      header: 'Ngày tour',
      render: (c) => c.desiredTourDate || '—',
    },
    { key: 'status', header: 'Trạng thái', render: (c) => <StatusPill status={c.status} /> },
    {
      key: 'submittedAt',
      header: 'Ngày gửi duyệt',
      render: (c) => (c.submittedAt ? new Date(c.submittedAt).toLocaleDateString('vi-VN') : '—'),
    },
    {
      key: 'reference',
      header: 'Tham chiếu',
      render: (c) => <span className="font-mono text-xs text-neutral-400">#{c.id.slice(0, 8)}</span>,
    },
  ]

  if (loading) return null

  return (
    <>
      <PageHeader
        eyebrow="Quản lý chuyến tham quan"
        title="Hợp đồng chờ duyệt nội dung"
        description="Duyệt nội dung TRƯỚC khi in/ký với trường — chỉ các hợp đồng lệch mẫu chuẩn, vượt ngưỡng giá trị hoặc của trường chưa dùng hệ thống."
        onRefresh={reload}
      />
      <FilterBar placeholder="Tìm theo trường, hoạt động, ngày tour hoặc mã tham chiếu..." value={search} onChange={setSearch} />
      {rows.length === 0 ? (
        <EmptyState
          icon={FileCheck2}
          title="Không có hợp đồng nào chờ duyệt"
          description="Hợp đồng khớp mẫu chuẩn được duyệt tự động — chỉ bản lệch chuẩn mới xuất hiện tại đây."
        />
      ) : (
        <DataTable columns={columns} rows={rows} onRowClick={(c) => navigate(`/tour-manager/contracts/${c.id}/review`)} />
      )}
    </>
  )
}

export default PendingContractsPage
