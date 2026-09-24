import { useCallback, useEffect, useState } from 'react'
import { Paper, Typography } from '@mui/material'

import EmptyState from '../../../../shared/components/ui/EmptyState'
import InlineSpinner from '../../../../shared/components/ui/InlineSpinner'
import AccompanyingTab from '../../../operation-plan/components/AccompanyingTab'
import ConsentStatusPanel from '../../../operation-plan/components/ConsentStatusPanel'
import VehiclesTab from '../../../operation-plan/components/VehiclesTab'
import { getOperationPlanByBooking } from '../../../operation-plan/api/operationPlanApi'
import { rosterApi } from '../../../roster/api/rosterApi'
import { Users } from 'lucide-react'

function BookingStudentsTab({ booking }) {
  const [plan, setPlan] = useState(null)
  const [accompanying, setAccompanying] = useState([])
  const [stats, setStats] = useState({ totalActive: 0, faceEnrolledCount: 0 })
  const [loading, setLoading] = useState(true)

  const load = useCallback(async () => {
    if (!booking?.id) {
      setPlan(null)
      setAccompanying([])
      setStats({ totalActive: 0, faceEnrolledCount: 0 })
      setLoading(false)
      return
    }
    setLoading(true)
    try {
      const [operationPlan, students, adults] = await Promise.all([
        getOperationPlanByBooking(booking.id).catch(() => null),
        rosterApi.listStudents(booking.id, { status: 'ACTIVE', page: 0, size: 1 }).catch(() => ({})),
        rosterApi.listAccompanying(booking.id, { status: 'ACTIVE' }).catch(() => []),
      ])
      setPlan(operationPlan)
      setAccompanying(adults || [])
      setStats({
        totalActive: students.totalActive ?? 0,
        faceEnrolledCount: students.faceEnrolledCount ?? 0,
      })
    } catch {
      setPlan(null)
      setAccompanying([])
      setStats({ totalActive: 0, faceEnrolledCount: 0 })
    } finally {
      setLoading(false)
    }
  }, [booking])

  useEffect(() => {
    void load()
  }, [load])

  if (loading) {
    return (
      <div className="flex justify-center py-16">
        <InlineSpinner size={28} />
      </div>
    )
  }

  if (!plan) {
    return (
      <EmptyState
        icon={Users}
        title="Chưa có danh sách học sinh"
        description="Danh sách sẽ xuất hiện khi booking này đã có kế hoạch vận hành và được import học sinh."
      />
    )
  }

  return (
    <div className="space-y-4">
      {plan.rosterLockedAt ? <ConsentStatusPanel plan={plan} schoolView /> : null}
      <VehiclesTab
        plan={plan}
        booking={booking}
        accompanying={accompanying}
        studentTotalActive={stats.totalActive}
        faceEnrolledCount={stats.faceEnrolledCount}
        canEdit={false}
        canImport={!plan.rosterLockedAt}
        reload={load}
      />
      <Paper variant="outlined" sx={{ p: { xs: 2, md: 2.5 } }}>
        <Typography variant="h6" sx={{ mb: 2, fontWeight: 800 }}>
          Phụ huynh và giáo viên đi cùng
        </Typography>
        <AccompanyingTab
          plan={plan}
          accompanying={accompanying}
          canEdit={false}
          canManageRoster={!plan.rosterLockedAt}
          reload={load}
        />
      </Paper>
    </div>
  )
}

export default BookingStudentsTab
