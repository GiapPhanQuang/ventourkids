import { useCallback, useEffect, useMemo, useState } from 'react'
import {
  Alert,
  Box,
  Button,
  Chip,
  CircularProgress,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Grid,
  Paper,
  Stack,
  TextField,
  Typography,
} from '@mui/material'
import ArrowForwardIcon from '@mui/icons-material/ArrowForward'
import AssignmentOutlinedIcon from '@mui/icons-material/AssignmentOutlined'
import DirectionsBusOutlinedIcon from '@mui/icons-material/DirectionsBusOutlined'
import LocationOnOutlinedIcon from '@mui/icons-material/LocationOnOutlined'
import PersonOutlineOutlinedIcon from '@mui/icons-material/PersonOutlineOutlined'
import PlaylistAddCheckOutlinedIcon from '@mui/icons-material/PlaylistAddCheckOutlined'
import ReplayOutlinedIcon from '@mui/icons-material/ReplayOutlined'
import WarningAmberOutlinedIcon from '@mui/icons-material/WarningAmberOutlined'
import { useNavigate } from 'react-router-dom'
import { toast } from 'sonner'

import {
  claimOperationPlan,
  findOperationPlanQueue,
  findVehicleInspectionFailures,
} from '../../operation-plan/api/operationPlanApi'
import { updateOperationVehicle } from '../../operation-plan/api/operationVehicleApi'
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

function normalizeDriverPhone(value) {
  const raw = String(value || '').trim()
  if (!raw) return ''
  if (raw.startsWith('+')) return raw.replace(/\s+/g, '')
  const digits = raw.replace(/\D/g, '')
  if (digits.startsWith('84')) return `+${digits}`
  if (digits.startsWith('0')) return `+84${digits.slice(1)}`
  return `+${digits}`
}

function isValidDriverPhone(value) {
  return /^\+[1-9]\d{7,14}$/.test(normalizeDriverPhone(value))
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
          md: 'minmax(200px,2fr) 120px minmax(160px, 1fr) 120px auto',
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
      <Typography variant="body2" sx={{ color: 'text.secondary', fontWeight: 500 }}>
        {plan.expectedStudentCount ?? '—'} HS / {plan.expectedTeacherCount ?? '—'} GV / {plan.expectedParentCount ?? '—'} PH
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
  const [inspectionFails, setInspectionFails] = useState([])
  const [loading, setLoading] = useState(true)
  const [claimingId, setClaimingId] = useState(null)
  const [error, setError] = useState('')
  const [replaceTarget, setReplaceTarget] = useState(null)
  const [replacePlate, setReplacePlate] = useState('')
  const [replaceDriverName, setReplaceDriverName] = useState('')
  const [replaceDriverPhone, setReplaceDriverPhone] = useState('')
  const [replacing, setReplacing] = useState(false)

  const load = useCallback(async () => {
    setError('')
    try {
      const [queue, myPlans, fails] = await Promise.all([
        findOperationPlanQueue({ unassigned: true }),
        findOperationPlanQueue({ mine: true }),
        findVehicleInspectionFailures().catch(() => []),
      ])
      setUnassigned(Array.isArray(queue) ? queue : [])
      setMine(Array.isArray(myPlans) ? myPlans : [])
      setInspectionFails(Array.isArray(fails) ? fails : [])
    } catch (err) {
      setError(err?.message || 'Không tải được dữ liệu dashboard.')
      setUnassigned([])
      setMine([])
      setInspectionFails([])
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    load()
  }, [load])

  const openReplaceDialog = (row) => {
    setReplaceTarget(row)
    setReplacePlate('')
    setReplaceDriverName('')
    setReplaceDriverPhone('')
  }

  const closeReplaceDialog = () => {
    if (replacing) return
    setReplaceTarget(null)
  }

  const handleReplaceVehicle = async () => {
    if (!replaceTarget?.operationPlanId || !replaceTarget?.operationVehicleId) {
      toast.error('Thiếu thông tin xe cần đổi.')
      return
    }
    if (!replacePlate.trim()) {
      toast.error('Vui lòng nhập biển số xe thay thế.')
      return
    }
    if (replaceDriverPhone.trim() && !isValidDriverPhone(replaceDriverPhone)) {
      toast.error('SĐT tài xế không hợp lệ. Nhập ví dụ: 0912345678 hoặc +84912345678.')
      return
    }
    setReplacing(true)
    try {
      await updateOperationVehicle(replaceTarget.operationPlanId, replaceTarget.operationVehicleId, {
        plateNumber: replacePlate.trim(),
        driverName: replaceDriverName.trim() || null,
        driverPhone: replaceDriverPhone.trim() ? normalizeDriverPhone(replaceDriverPhone) : null,
      })
      toast.success('Đã cập nhật xe thay thế. Giáo viên sẽ kiểm tra lại.')
      setReplaceTarget(null)
      await load()
    } catch (err) {
      toast.error(err?.message || 'Đổi xe không thành công.')
    } finally {
      setReplacing(false)
    }
  }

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

      <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', overflow: 'hidden' }}>
        <Box sx={{ px: 2, py: 1.5, borderBottom: '1px solid', borderColor: 'divider', bgcolor: '#FFF5F5' }}>
          <SectionHeader
            title={`Xe kiểm tra không đạt (${inspectionFails.length})`}
            action={
              <Chip
                size="small"
                color="error"
                icon={<WarningAmberOutlinedIcon />}
                label="Chờ đổi xe"
                variant="outlined"
              />
            }
          />
        </Box>
        {inspectionFails.length === 0 ? (
          <Box sx={{ p: 2.5 }}>
            <Typography color="text.secondary" variant="body2">
              Không có xe đang chờ thay thế sau kiểm tra an toàn.
            </Typography>
          </Box>
        ) : (
          inspectionFails.map((row) => (
            <Box
              key={`${row.operationPlanId}-${row.operationVehicleId || row.planItemId}`}
              sx={{
                display: 'grid',
                gridTemplateColumns: {
                  xs: '1fr',
                  md: 'minmax(180px,1.4fr) minmax(160px,1.2fr) minmax(140px,1fr) auto',
                },
                alignItems: 'center',
                gap: { xs: 1, md: 2 },
                p: 2,
                borderBottom: '1px solid',
                borderColor: 'divider',
                '&:last-child': { borderBottom: 0 },
              }}
            >
              <Box>
                <Typography fontWeight={700}>{row.failedPlate || 'Chưa có biển số'}</Typography>
                <Typography color="text.secondary" variant="caption" display="block">
                  {[row.failedDriverName, row.reason].filter(Boolean).join(' · ') || 'Xe không đạt'}
                </Typography>
              </Box>
              <Box>
                <Typography fontWeight={600}>{row.tourLabel || 'Tour'}</Typography>
                <Typography color="text.secondary" variant="caption" display="block">
                  {formatDate(row.plannedDate)}
                </Typography>
              </Box>
              <Typography variant="body2" fontWeight={500}>
                {row.schoolName || '—'}
              </Typography>
              <Stack direction="row" spacing={1} flexWrap="wrap" justifyContent={{ xs: 'flex-start', md: 'flex-end' }}>
                <Button
                  size="small"
                  variant="contained"
                  color="warning"
                  disabled={!row.operationVehicleId}
                  onClick={() => openReplaceDialog(row)}
                >
                  Đổi xe
                </Button>
                <Button
                  size="small"
                  variant="outlined"
                  onClick={() =>
                    navigate(
                      `/operator/operation-plans/${row.operationPlanId}?tab=resources&resource=vehicles`,
                    )
                  }
                >
                  Mở kế hoạch
                </Button>
              </Stack>
            </Box>
          ))
        )}
      </Paper>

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
              label: 'Theo dõi HDV',
              hint: 'Điện thoại HDV & điểm dừng',
              to: '/tracking',
              icon: LocationOnOutlinedIcon,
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
                      HDV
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

      <Dialog open={Boolean(replaceTarget)} onClose={closeReplaceDialog} fullWidth maxWidth="sm">
        <DialogTitle>Đổi xe thay thế</DialogTitle>
        <DialogContent>
          <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
            {replaceTarget
              ? `${replaceTarget.schoolName || 'Trường'} · ${replaceTarget.tourLabel || 'Tour'} · xe cũ ${replaceTarget.failedPlate || '—'}`
              : ''}
          </Typography>
          <Stack spacing={2} sx={{ mt: 0.5 }}>
            <TextField
              label="Biển số mới"
              value={replacePlate}
              onChange={(e) => setReplacePlate(e.target.value)}
              required
              fullWidth
              autoFocus
            />
            <TextField
              label="Tên tài xế"
              value={replaceDriverName}
              onChange={(e) => setReplaceDriverName(e.target.value)}
              fullWidth
            />
            <TextField
              label="SĐT tài xế"
              value={replaceDriverPhone}
              onChange={(e) => setReplaceDriverPhone(e.target.value)}
              placeholder="0912345678"
              fullWidth
            />
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={closeReplaceDialog} disabled={replacing}>
            Hủy
          </Button>
          <Button variant="contained" color="warning" onClick={handleReplaceVehicle} disabled={replacing}>
            {replacing ? 'Đang lưu…' : 'Lưu xe thay thế'}
          </Button>
        </DialogActions>
      </Dialog>
    </Stack>
  )
}

function byPlannedDate(a, b) {
  const da = a.plannedDate || '9999-12-31'
  const db = b.plannedDate || '9999-12-31'
  return da.localeCompare(db)
}

export default TourOperatorDashboardPage
