import { useCallback, useEffect, useMemo, useState } from 'react'
import { ClipboardList, Inbox, UserCheck } from 'lucide-react'
import { useNavigate } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../shared/components/ui/Button'
import DataTable from '../../../shared/components/ui/DataTable'
import EmptyState from '../../../shared/components/ui/EmptyState'
import FilterBar from '../../../shared/components/ui/FilterBar'
import PageHeader from '../../../shared/components/ui/PageHeader'
import StatusPill from '../../../shared/components/ui/StatusPill'
import { claimOperationPlan, findOperationPlanQueue } from '../api/operationPlanApi'
import OpPlanMetricCard from '../components/OpPlanMetricCard'
import { OpPlanTableSkeleton } from '../components/OpPlanLoadingSkeleton'
import OpPlanTabs from '../components/OpPlanTabs'
import { STATUS_LABELS } from '../constants'

const QUEUE_TABS = [
  { id: 'Chưa nhận', icon: Inbox },
  { id: 'Của tôi', icon: UserCheck },
]

function OperationPlanQueuePage() {
  const navigate = useNavigate()
  const [tab, setTab] = useState('Chưa nhận')
  const [plans, setPlans] = useState([])
  const [loading, setLoading] = useState(true)
  const [refreshing, setRefreshing] = useState(false)
  const [claimingId, setClaimingId] = useState(null)
  const [search, setSearch] = useState('')
  const [counts, setCounts] = useState({ unassigned: null, mine: null })

  const fetchPlans = useCallback(() => {
    const params = tab === 'Chưa nhận' ? { unassigned: true } : { mine: true }
    return findOperationPlanQueue(params)
      .then(setPlans)
      .catch((error) => toast.error(error?.message || 'Không tải được danh sách kế hoạch vận hành.'))
  }, [tab])

  useEffect(() => {
    Promise.all([
      findOperationPlanQueue({ unassigned: true }),
      findOperationPlanQueue({ mine: true }),
    ])
      .then(([unassigned, mine]) => setCounts({ unassigned: unassigned.length, mine: mine.length }))
      .catch(() => setCounts({ unassigned: 0, mine: 0 }))
  }, [])

  useEffect(() => {
    setLoading(true)
    fetchPlans().finally(() => setLoading(false))
  }, [fetchPlans])

  const handleRefresh = async () => {
    setRefreshing(true)
    try {
      const [, unassigned, mine] = await Promise.all([
        fetchPlans(),
        findOperationPlanQueue({ unassigned: true }),
        findOperationPlanQueue({ mine: true }),
      ])
      setCounts({ unassigned: unassigned.length, mine: mine.length })
    } catch {
      // toast already shown by fetchPlans
    }
    setRefreshing(false)
  }

  const handleTabChange = (t) => {
    setTab(t)
    setSearch('')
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

  const filteredPlans = useMemo(() => {
    const q = search.trim().toLowerCase()
    if (!q) return plans
    return plans.filter(
      (p) =>
        (p.schoolName || '').toLowerCase().includes(q) ||
        (p.tourName || '').toLowerCase().includes(q) ||
        (p.plannedDate || '').includes(q) ||
        String(p.expectedStudentCount || '').includes(q),
    )
  }, [plans, search])

  const columns = [
    {
      key: 'schoolName',
      header: 'Trường / Tour',
      render: (p) => (
        <div>
          <span className="font-medium text-slate-900">{p.tourName || p.schoolName || '—'}</span>
          {p.tourName && p.schoolName ? (
            <p className="mt-0.5 text-xs text-slate-500">{p.schoolName}</p>
          ) : null}
          {p.plannedDate ? (
            <p className="mt-0.5 text-xs text-slate-500 sm:hidden">{p.plannedDate}</p>
          ) : null}
        </div>
      ),
    },
    { key: 'plannedDate', header: 'Ngày đi', render: (p) => p.plannedDate || '—' },
    {
      key: 'expectedStudentCount',
      header: 'HS',
      render: (p) => <span className="tabular-nums font-medium text-slate-800">{p.expectedStudentCount ?? '—'}</span>,
    },
    {
      key: 'expectedTeacherCount',
      header: 'GV',
      render: (p) => <span className="tabular-nums font-medium text-slate-800">{p.expectedTeacherCount ?? '—'}</span>,
    },
    {
      key: 'expectedParentCount',
      header: 'PH',
      render: (p) => <span className="tabular-nums font-medium text-slate-800">{p.expectedParentCount ?? '—'}</span>,
    },
    {
      key: 'expectedTourGuideCount',
      header: 'HDV',
      render: (p) => <span className="tabular-nums font-medium text-slate-800">{p.expectedTourGuideCount ?? '—'}</span>,
    },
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
                {claimingId === p.id ? 'Đang nhận…' : 'Nhận'}
              </Button>
            ),
          },
        ]
      : []),
  ]

  return (
    <>
      <PageHeader
        eyebrow="Vận hành"
        title="Kế hoạch vận hành"
        description="Nhận và làm việc với kế hoạch vận hành cho các chuyến đã xác nhận."
        onRefresh={handleRefresh}
        refreshing={refreshing}
      />

      <div className="mb-6 grid gap-4 sm:grid-cols-2">
        <OpPlanMetricCard
          icon={Inbox}
          label="Chờ nhận"
          value={counts.unassigned ?? '…'}
          hint="Kế hoạch chưa có người phụ trách"
          tone={counts.unassigned > 0 ? 'warning' : 'neutral'}
          onClick={() => handleTabChange('Chưa nhận')}
        />
        <OpPlanMetricCard
          icon={UserCheck}
          label="Của tôi"
          value={counts.mine ?? '…'}
          hint="Kế hoạch bạn đang phụ trách"
          tone={counts.mine > 0 ? 'success' : 'neutral'}
          onClick={() => handleTabChange('Của tôi')}
        />
      </div>

      <OpPlanTabs tabs={QUEUE_TABS} active={tab} onChange={handleTabChange} />

      <div className="mt-4">
        <FilterBar
          placeholder="Tìm theo trường, ngày đi, sĩ số..."
          value={search}
          onChange={setSearch}
        />
      </div>

      <div className="mt-4">
        {loading ? (
          <OpPlanTableSkeleton rows={6} />
        ) : filteredPlans.length > 0 ? (
          <DataTable
            columns={columns}
            rows={filteredPlans}
            onRowClick={(p) => navigate(`/operator/operation-plans/${p.id}`)}
          />
        ) : (
          <EmptyState
            icon={ClipboardList}
            title={
              search
                ? 'Không tìm thấy kế hoạch phù hợp'
                : tab === 'Chưa nhận'
                  ? 'Không có kế hoạch chờ nhận'
                  : 'Bạn chưa nhận kế hoạch nào'
            }
            description={
              search
                ? 'Thử từ khoá khác hoặc xoá bộ lọc.'
                : tab === 'Chưa nhận'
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
