import { useCallback, useEffect, useState } from 'react'
import { ClipboardList } from 'lucide-react'
import { useNavigate } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../shared/components/ui/Button'
import DataTable from '../../../shared/components/ui/DataTable'
import EmptyState from '../../../shared/components/ui/EmptyState'
import PageHeader from '../../../shared/components/ui/PageHeader'
import StatusPill from '../../../shared/components/ui/StatusPill'
import Tabs from '../../../shared/components/ui/Tabs'
import { claimOperationPlan, findOperationPlanQueue } from '../api/operationPlanApi'
import { STATUS_LABELS } from '../constants'

const TABS = ['Chưa nhận', 'Của tôi']

function OperationPlanQueuePage() {
  const navigate = useNavigate()
  const [tab, setTab] = useState('Chưa nhận')
  const [plans, setPlans] = useState([])
  const [loading, setLoading] = useState(true)
  const [claimingId, setClaimingId] = useState(null)

  const fetchPlans = useCallback(() => {
    const params = tab === 'Chưa nhận' ? { unassigned: true } : { mine: true }
    return findOperationPlanQueue(params)
      .then(setPlans)
      .catch((error) => toast.error(error?.message || 'Không tải được danh sách kế hoạch vận hành.'))
  }, [tab])

  useEffect(() => {
    fetchPlans().finally(() => setLoading(false))
  }, [fetchPlans])

  const handleTabChange = (t) => {
    setTab(t)
    setLoading(true)
  }

  const handleClaim = async (planId) => {
    setClaimingId(planId)
    try {
      await claimOperationPlan(planId)
      toast.success('Đã nhận kế hoạch vận hành.')
      navigate(`/operator/operation-plans/${planId}`)
    } catch (error) {
      if (error?.details?.code === 'OPPLAN_ALREADY_CLAIMED') {
        toast.error('Kế hoạch đã có người nhận.')
        fetchPlans()
      } else {
        toast.error(error?.message || 'Nhận kế hoạch không thành công.')
      }
    } finally {
      setClaimingId(null)
    }
  }

  const columns = [
    {
      key: 'schoolName',
      header: 'Trường',
      render: (p) => <span className="font-medium text-neutral-900">{p.schoolName || '—'}</span>,
    },
    { key: 'plannedDate', header: 'Ngày đi', render: (p) => p.plannedDate || '—' },
    { key: 'expectedStudentCount', header: 'Sĩ số', render: (p) => p.expectedStudentCount ?? '—' },
    {
      key: 'status',
      header: 'Trạng thái',
      render: (p) => <StatusPill status={p.status} label={STATUS_LABELS[p.status]} />,
    },
    ...(tab === 'Chưa nhận'
      ? [
          {
            key: 'actions',
            header: '',
            render: (p) => (
              <Button
                size="sm"
                onClick={(e) => {
                  e.stopPropagation()
                  handleClaim(p.id)
                }}
                disabled={claimingId === p.id}
              >
                Nhận
              </Button>
            ),
          },
        ]
      : []),
  ]

  if (loading) return null

  return (
    <>
      <PageHeader
        eyebrow="Vận hành"
        title="Kế hoạch vận hành"
        description="Nhận và làm việc với kế hoạch vận hành cho các chuyến đã xác nhận."
      />
      <Tabs tabs={TABS} active={tab} onChange={handleTabChange} />
      <div className="mt-6">
        {plans.length > 0 ? (
          <DataTable
            columns={columns}
            rows={plans}
            onRowClick={(p) => navigate(`/operator/operation-plans/${p.id}`)}
          />
        ) : (
          <EmptyState
            icon={ClipboardList}
            title={tab === 'Chưa nhận' ? 'Không có kế hoạch chờ nhận' : 'Bạn chưa nhận kế hoạch nào'}
            description={
              tab === 'Chưa nhận'
                ? 'Mọi kế hoạch vận hành đang chờ lên kế hoạch đều đã có người phụ trách.'
                : 'Sang tab "Chưa nhận" để nhận một kế hoạch vận hành.'
            }
          />
        )}
      </div>
    </>
  )
}

export default OperationPlanQueuePage
