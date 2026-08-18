import { useCallback, useEffect, useMemo, useState } from 'react'
import {
  Alert,
  Box,
  Button,
  Chip,
  CircularProgress,
  Grid,
  Paper,
  Stack,
  Typography,
} from '@mui/material'
import ArrowForwardIcon from '@mui/icons-material/ArrowForward'
import AssignmentOutlinedIcon from '@mui/icons-material/AssignmentOutlined'
import DirectionsBusOutlinedIcon from '@mui/icons-material/DirectionsBusOutlined'
import LiveTvOutlinedIcon from '@mui/icons-material/LiveTvOutlined'
import LocationOnOutlinedIcon from '@mui/icons-material/LocationOnOutlined'
import PersonOutlineOutlinedIcon from '@mui/icons-material/PersonOutlineOutlined'
import PlaylistAddCheckOutlinedIcon from '@mui/icons-material/PlaylistAddCheckOutlined'
import ReplayOutlinedIcon from '@mui/icons-material/ReplayOutlined'
import WarningAmberOutlinedIcon from '@mui/icons-material/WarningAmberOutlined'
import { useNavigate } from 'react-router-dom'
import { toast } from 'sonner'

import { claimOperationPlan, findOperationPlanQueue } from '../../operation-plan/api/operationPlanApi'
import { STATUS_LABELS } from '../../operation-plan/constants'
import { useAuthStore } from '../../auth/store/authStore'

const PREP_STATUSES = new Set(['PENDING_PLANNING', 'PLANNING', 'IN_REVIEW', 'APPROVED'])
const LIVE_STATUSES = new Set(['READY', 'IN_PROGRESS'])
const RETURNED_HINT = 'PLANNING' // after TM reject, plan returns to PLANNING for operator to fix

function formatDate(value) {
  if (!value) return 'Chưa xếp ngày'
  try {
    const d = new Date(value)
    if (Number.isNaN(d.getTime())) return value
    return d.toLocaleDateString('vi-VN', { day: '2-digit', month: '2-digit', year: 'numeric' })
  } catch {
    return value
  }
}

function daysUntil(value) {
  if (!value) return null
  const target = new Date(value)
  if (Number.isNaN(target.getTime())) return null
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  target.setHours(0, 0, 0, 0)
  return Math.round((target.getTime() - today.getTime()) / 86400000)
}

function urgencyChip(plannedDate) {
  const days = daysUntil(plannedDate)
  if (days == null) return { label: 'Chưa có ngày', color: 'default' }
  if (days < 0) return { label: `Quá hạn ${Math.abs(days)} ngày`, color: 'error' }
  if (days === 0) return { label: 'Hôm nay', color: 'error' }
  if (days <= 3) return { label: `Còn ${days} ngày`, color: 'warning' }
  if (days <= 7) return { label: `Còn ${days} ngày`, color: 'info' }
  return { label: `Còn ${days} ngày`, color: 'default' }
}

function statusChipColor(status) {
  switch (status) {
    case 'PENDING_PLANNING':
      return 'default'
    case 'PLANNING':
      return 'info'
    case 'IN_REVIEW':
      return 'warning'
    case 'APPROVED':
    case 'READY':
      return 'success'
    case 'IN_PROGRESS':
      return 'error'
    case 'COMPLETED':
      return 'default'
    case 'CANCELLED':
      return 'default'
    default:
      return 'default'
  }
}

function SectionHeader({ title, action }) {
  return (
    <Stack direction="row" alignItems="center" justifyContent="space-between" spacing={2}>
      <Typography variant="h6">{title}</Typography>
      {action}
    </Stack>
  )
}

function MetricCard({ label, value, helper, color, tint, icon: Icon, onClick }) {
  return (
    <Paper
      component="button"
      type="button"
      elevation={0}
      onClick={onClick}
      sx={{
        width: '100%',
        border: '1px solid',
        borderColor: 'divider',
        bgcolor: 'background.paper',
        p: 2.25,
        textAlign: 'left',
        cursor: onClick ? 'pointer' : 'default',
        transition: 'transform 180ms ease, box-shadow 180ms ease',
        '&:hover': onClick
          ? { boxShadow: '0 6px 18px rgba(13,27,42,.09)', transform: 'translateY(-2px)' }
          : undefined,
        '&:focus-visible': { outline: '3px solid #90CDF4', outlineOffset: 2 },
      }}
    >
      <Stack direction="row" justifyContent="space-between" alignItems="flex-start" spacing={1.5}>
        <Box>
          <Typography color="text.secondary" variant="caption" sx={{ fontWeight: 600, letterSpacing: 0.3 }}>
            {label}
          </Typography>
          <Typography sx={{ fontSize: 28, fontWeight: 800, lineHeight: 1.2, mt: 0.75, color }}>{value}</Typography>
          <Typography color="text.secondary" variant="caption" sx={{ display: 'block', mt: 0.75 }}>
            {helper}
          </Typography>
        </Box>
        <Box
          sx={{
            width: 40,
            height: 40,
            borderRadius: 2,
            bgcolor: tint,
            color,
            display: 'grid',
            placeItems: 'center',
            flexShrink: 0,
          }}
        >
          <Icon fontSize="small" />
        </Box>
      </Stack>
    </Paper>
  )
}

function PlanRow({ plan, actions }) {
  const urgency = urgencyChip(plan.plannedDate)
  return (
    <Box
      sx={{
        display: 'grid',
        gridTemplateColumns: {
          xs: '1fr',
          md: 'minmax(180px,1.4fr) 110px 70px minmax(120px,0.9fr) auto',
        },
        alignItems: 'center',
        gap: { xs: 1.25, md: 2 },
        p: 2,
        borderBottom: '1px solid',
        borderColor: 'divider',
        '&:last-child': { borderBottom: 0 },
      }}
    >
      <Box>
        <Typography fontWeight={700}>{plan.tourName || plan.schoolName || 'Chuyến tham quan'}</Typography>
        <Typography color="text.secondary" variant="caption" display="block">
          {[plan.schoolName, formatDate(plan.plannedDate)].filter(Boolean).join(' · ')}
        </Typography>
      </Box>
      <Chip size="small" color={statusChipColor(plan.status)} label={STATUS_LABELS[plan.status] || plan.status} />
      <Typography variant="body2" sx={{ whiteSpace: 'nowrap' }}>
        {plan.expectedStudentCount ?? '—'} HS / {plan.expectedTeacherCount ?? '—'} GV / {plan.expectedParentCount ?? '—'} PH / {plan.expectedTourGuideCount ?? '—'} HDV
      </Typography>
      <Chip size="small" color={urgency.color} label={urgency.label} variant="outlined" />
      <Stack direction="row" spacing={1} justifyContent={{ xs: 'flex-start', md: 'flex-end' }} flexWrap="wrap">
        {actions}
      </Stack>
    </Box>
  )
}

function TourOperatorDashboardPage() {
  const navigate = useNavigate()
  const user = useAuthStore((state) => state.user)
  const [unassigned, setUnassigned] = useState([])
  const [mine, setMine] = useState([])
  const [loading, setLoading] = useState(true)
  const [claimingId, setClaimingId] = useState(null)
  const [error, setError] = useState('')

  const load = useCallback(async () => {
    setError('')
    try {
      const [queue, myPlans] = await Promise.all([
        findOperationPlanQueue({ unassigned: true }),
        findOperationPlanQueue({ mine: true }),
      ])
      setUnassigned(Array.isArray(queue) ? queue : [])
      setMine(Array.isArray(myPlans) ? myPlans : [])
    } catch (err) {
      setError(err?.message || 'Không tải được dữ liệu dashboard.')
      setUnassigned([])
      setMine([])
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    load()
  }, [load])

  const preparing = useMemo(
    () => mine.filter((p) => PREP_STATUSES.has(p.status)).sort(byPlannedDate),
    [mine],
  )
  const returnedLike = useMemo(
    () => mine.filter((p) => p.status === RETURNED_HINT).sort(byPlannedDate),
    [mine],
  )
  const liveOrReady = useMemo(
    () => mine.filter((p) => LIVE_STATUSES.has(p.status)).sort(byPlannedDate),
    [mine],
  )
  const upcoming = useMemo(
    () =>
      mine
        .filter((p) => p.status !== 'COMPLETED' && p.status !== 'CANCELLED')
        .sort(byPlannedDate)
        .slice(0, 8),
    [mine],
  )
  const urgentPrep = useMemo(
    () =>
      preparing
        .filter((p) => {
          const days = daysUntil(p.plannedDate)
          return days != null && days <= 7
        })
        .slice(0, 6),
    [preparing],
  )

  const handleClaim = async (planId) => {
    setClaimingId(planId)
    try {
      await claimOperationPlan(planId)
      toast.success('Đã nhận kế hoạch vận hành.')
      navigate(`/operator/operation-plans/${planId}`)
    } catch (err) {
      if (err?.details?.code === 'OPPLAN_ALREADY_CLAIMED') {
        toast.error('Kế hoạch đã có người nhận.')
        load()
      } else {
        toast.error(err?.message || 'Nhận kế hoạch không thành công.')
      }
    } finally {
      setClaimingId(null)
    }
  }

  if (loading) {
    return (
      <Box sx={{ display: 'grid', placeItems: 'center', minHeight: 280 }}>
        <CircularProgress size={32} />
      </Box>
    )
  }

  return (
    <Stack spacing={3}>
      <Stack
        direction={{ xs: 'column', md: 'row' }}
        justifyContent="space-between"
        alignItems={{ xs: 'flex-start', md: 'center' }}
        spacing={2}
      >
        <Box>
          <Typography variant="h5" fontWeight={800}>
            Xin chào{user?.fullName ? `, ${user.fullName}` : ''}
          </Typography>
          <Typography color="text.secondary" variant="body2">
            Không gian làm việc điều hành — nhận kế hoạch, chuẩn bị chuyến và theo dõi vận hành.
          </Typography>
        </Box>
        <Stack direction="row" spacing={1} flexWrap="wrap">
          <Button
            variant="contained"
            startIcon={<AssignmentOutlinedIcon />}
            onClick={() => navigate('/operator/operation-plans')}
          >
            Kế hoạch vận hành
          </Button>
          <Button
            variant="outlined"
            startIcon={<PersonOutlineOutlinedIcon />}
            onClick={() => navigate('/students')}
          >
            Danh sách học sinh
          </Button>
        </Stack>
      </Stack>

      {error ? <Alert severity="error">{error}</Alert> : null}

      <Grid container spacing={2}>
        <Grid size={{ xs: 12, sm: 6, lg: 3 }}>
          <MetricCard
            label="Chưa nhận"
            value={unassigned.length}
            helper="Kế hoạch chờ operator nhận"
            color="#2B6CB0"
            tint="#EBF8FF"
            icon={PlaylistAddCheckOutlinedIcon}
            onClick={() => navigate('/operator/operation-plans')}
          />
        </Grid>
        <Grid size={{ xs: 12, sm: 6, lg: 3 }}>
          <MetricCard
            label="Đang chuẩn bị"
            value={preparing.length}
            helper="PLANNING / chờ duyệt / đã duyệt"
            color="#C05621"
            tint="#FFFAF0"
            icon={AssignmentOutlinedIcon}
            onClick={() => navigate('/operator/operation-plans')}
          />
        </Grid>
        <Grid size={{ xs: 12, sm: 6, lg: 3 }}>
          <MetricCard
            label="Cần sửa (PLANNING)"
            value={returnedLike.length}
            helper="Gồm kế hoạch bị trả lại để chỉnh"
            color="#C53030"
            tint="#FFF5F5"
            icon={ReplayOutlinedIcon}
            onClick={() => navigate('/operator/operation-plans')}
          />
        </Grid>
        <Grid size={{ xs: 12, sm: 6, lg: 3 }}>
          <MetricCard
            label="Sẵn sàng / đang đi"
            value={liveOrReady.length}
            helper="READY hoặc IN_PROGRESS"
            color="#2C7A7B"
            tint="#E6FFFA"
            icon={DirectionsBusOutlinedIcon}
            onClick={() => navigate('/tracking')}
          />
        </Grid>
      </Grid>

      <Stack spacing={1.5}>
        <SectionHeader
          title="Thao tác nhanh"
          action={
            <Button size="small" endIcon={<ArrowForwardIcon />} onClick={() => navigate('/operator/operation-plans')}>
              Xem hàng đợi
            </Button>
          }
        />
        <Grid container spacing={1.5}>
          {[
            {
              label: 'Nhận kế hoạch mới',
              hint: `${unassigned.length} đang chờ`,
              to: '/operator/operation-plans',
              icon: PlaylistAddCheckOutlinedIcon,
            },
            {
              label: 'Theo dõi GPS',
              hint: 'Xe & điểm dừng',
              to: '/tracking',
              icon: LocationOnOutlinedIcon,
            },
            {
              label: 'Livestream',
              hint: 'Phiên đang phát',
              to: '/operations/live',
              icon: LiveTvOutlinedIcon,
            },
            {
              label: 'Roster học sinh',
              hint: 'Import & chốt danh sách',
              to: '/students',
              icon: PersonOutlineOutlinedIcon,
            },
          ].map((item) => {
            const Icon = item.icon
            return (
              <Grid key={item.label} size={{ xs: 12, sm: 6, md: 3 }}>
                <Paper
                  component="button"
                  type="button"
                  elevation={0}
                  onClick={() => navigate(item.to)}
                  sx={{
                    width: '100%',
                    p: 2,
                    border: '1px solid',
                    borderColor: 'divider',
                    textAlign: 'left',
                    cursor: 'pointer',
                    bgcolor: 'background.paper',
                    '&:hover': { borderColor: 'primary.light', bgcolor: 'action.hover' },
                  }}
                >
                  <Stack direction="row" spacing={1.5} alignItems="center">
                    <Icon color="primary" fontSize="small" />
                    <Box>
                      <Typography fontWeight={700} variant="body2">
                        {item.label}
                      </Typography>
                      <Typography color="text.secondary" variant="caption">
                        {item.hint}
                      </Typography>
                    </Box>
                  </Stack>
                </Paper>
              </Grid>
            )
          })}
        </Grid>
      </Stack>

      {unassigned.length > 0 ? (
        <Stack spacing={1.5}>
          <SectionHeader
            title="Kế hoạch chờ nhận"
            action={
              <Button size="small" endIcon={<ArrowForwardIcon />} onClick={() => navigate('/operator/operation-plans')}>
                Tất cả
              </Button>
            }
          />
          <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', overflow: 'hidden' }}>
            {unassigned.slice(0, 5).map((plan) => (
              <PlanRow
                key={plan.id}
                plan={plan}
                actions={
                  <Button
                    size="small"
                    variant="contained"
                    disabled={claimingId === plan.id}
                    onClick={() => handleClaim(plan.id)}
                  >
                    {claimingId === plan.id ? 'Đang nhận…' : 'Nhận'}
                  </Button>
                }
              />
            ))}
          </Paper>
        </Stack>
      ) : null}

      <Stack spacing={1.5}>
        <SectionHeader
          title="Việc cần xử lý sớm"
          action={
            urgentPrep.length > 0 ? (
              <Chip
                size="small"
                color="warning"
                icon={<WarningAmberOutlinedIcon />}
                label={`${urgentPrep.length} chuyến ≤ 7 ngày`}
              />
            ) : null
          }
        />
        <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', overflow: 'hidden' }}>
          {urgentPrep.length > 0 ? (
            urgentPrep.map((plan) => (
              <PlanRow
                key={plan.id}
                plan={plan}
                actions={
                  <Button
                    size="small"
                    variant="outlined"
                    onClick={() => navigate(`/operator/operation-plans/${plan.id}`)}
                  >
                    Mở workspace
                  </Button>
                }
              />
            ))
          ) : (
            <Box sx={{ p: 3 }}>
              <Typography color="text.secondary" variant="body2">
                Không có chuyến đang chuẩn bị trong 7 ngày tới. Tiếp tục theo dõi hàng đợi và roster.
              </Typography>
            </Box>
          )}
        </Paper>
      </Stack>

      {liveOrReady.length > 0 ? (
        <Stack spacing={1.5}>
          <SectionHeader title="Vận hành hôm nay / sắp khởi hành" />
          <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', overflow: 'hidden' }}>
            {liveOrReady.map((plan) => (
              <PlanRow
                key={plan.id}
                plan={plan}
                actions={
                  <>
                    <Button
                      size="small"
                      variant="outlined"
                      onClick={() => navigate(`/operator/operation-plans/${plan.id}`)}
                    >
                      Workspace
                    </Button>
                    <Button
                      size="small"
                      startIcon={<LocationOnOutlinedIcon />}
                      onClick={() => navigate(`/tracking?operationPlanId=${plan.id}`)}
                    >
                      GPS
                    </Button>
                    <Button
                      size="small"
                      startIcon={<LiveTvOutlinedIcon />}
                      onClick={() => navigate(`/tours/${plan.id}/livestream`)}
                    >
                      Live
                    </Button>
                  </>
                }
              />
            ))}
          </Paper>
        </Stack>
      ) : null}

      <Stack spacing={1.5}>
        <SectionHeader
          title="Chuyến của tôi"
          action={
            <Button size="small" endIcon={<ArrowForwardIcon />} onClick={() => navigate('/operator/operation-plans')}>
              Xem tất cả
            </Button>
          }
        />
        <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', overflow: 'hidden' }}>
          {upcoming.length > 0 ? (
            upcoming.map((plan) => (
              <PlanRow
                key={plan.id}
                plan={plan}
                actions={
                  <Button
                    size="small"
                    endIcon={<ArrowForwardIcon />}
                    onClick={() => navigate(`/operator/operation-plans/${plan.id}`)}
                  >
                    Mở
                  </Button>
                }
              />
            ))
          ) : (
            <Box sx={{ p: 3 }}>
              <Typography color="text.secondary" variant="body2">
                Bạn chưa nhận kế hoạch nào. Sang tab «Chưa nhận» để nhận chuyến.
              </Typography>
              <Button sx={{ mt: 1.5 }} size="small" onClick={() => navigate('/operator/operation-plans')}>
                Mở hàng đợi
              </Button>
            </Box>
          )}
        </Paper>
      </Stack>
    </Stack>
  )
}

function byPlannedDate(a, b) {
  const da = a.plannedDate || '9999-12-31'
  const db = b.plannedDate || '9999-12-31'
  return da.localeCompare(db)
}

export default TourOperatorDashboardPage
