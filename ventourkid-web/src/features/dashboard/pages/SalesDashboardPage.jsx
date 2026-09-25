import { useCallback, useEffect, useMemo, useState } from 'react'
import {
  Alert,
  Box,
  Button,
  Chip,
  CircularProgress,
  LinearProgress,
  Paper,
  Stack,
  Typography,
} from '@mui/material'
import AddIcon from '@mui/icons-material/Add'
import ArrowForwardIcon from '@mui/icons-material/ArrowForward'
import AssignmentOutlinedIcon from '@mui/icons-material/AssignmentOutlined'
import CheckCircleOutlinedIcon from '@mui/icons-material/CheckCircleOutlined'
import DescriptionOutlinedIcon from '@mui/icons-material/DescriptionOutlined'
import ForumOutlinedIcon from '@mui/icons-material/ForumOutlined'
import MarkEmailReadOutlinedIcon from '@mui/icons-material/MarkEmailReadOutlined'
import PendingActionsOutlinedIcon from '@mui/icons-material/PendingActionsOutlined'
import RefreshOutlinedIcon from '@mui/icons-material/RefreshOutlined'
import ReplayOutlinedIcon from '@mui/icons-material/ReplayOutlined'
import { useNavigate } from 'react-router-dom'
import { toast } from 'sonner'

import { useAuthStore } from '../../auth/store/authStore'
import { listBookings } from '../../booking/api/bookingApi'
import { bookingStatusLabel } from '../../booking/constants'
import { isStageOverdue, SALES_OPEN_STATUSES } from '../utils/salesMetrics'
import { displayPersonName } from '../../roster/constants'

const FUNNEL_STAGES = [
  { status: 'PENDING', label: 'Chờ tiếp nhận' },
  { status: 'IN_CONSULTATION', label: 'Đang tư vấn' },
  { status: 'PROPOSAL_SENT', label: 'Đã gửi đề xuất' },
  { status: 'ACCEPTED', label: 'Đã chấp nhận' },
  { status: 'CONFIRMED', label: 'Đã xác nhận' },
]

const ACTION_STATUSES = new Set(['PENDING', 'IN_CONSULTATION', 'PROPOSAL_SENT', 'ACCEPTED'])

const headerBtnSx = {
  minHeight: 36,
  height: 36,
  px: 1.75,
  py: 0,
  borderRadius: 999,
  textTransform: 'none',
  fontSize: '0.875rem',
  fontWeight: 600,
  lineHeight: 1.2,
  boxShadow: 'none',
  whiteSpace: 'nowrap',
  '& .MuiButton-startIcon, & .MuiButton-endIcon': {
    marginLeft: 0.5,
    marginRight: 0.5,
  },
  '& .MuiButton-startIcon > *:nth-of-type(1), & .MuiButton-endIcon > *:nth-of-type(1)': {
    fontSize: 16,
  },
}

const KPI_DEFS = [
  {
    status: 'PENDING',
    label: 'Chờ tiếp nhận',
    helper: 'Booking mới cần nhận xử lý',
    color: '#0369A1',
    tint: '#E0F2FE',
    icon: PendingActionsOutlinedIcon,
  },
  {
    status: 'IN_CONSULTATION',
    label: 'Đang tư vấn',
    helper: 'Cần tạo / cập nhật đề xuất',
    color: '#B45309',
    tint: '#FEF3C7',
    icon: ForumOutlinedIcon,
  },
  {
    status: 'PROPOSAL_SENT',
    label: 'Đã gửi đề xuất',
    helper: 'Đang chờ nhà trường phản hồi',
    color: '#1D4ED8',
    tint: '#DBEAFE',
    icon: MarkEmailReadOutlinedIcon,
  },
  {
    status: 'ACCEPTED',
    label: 'Cần hợp đồng',
    helper: 'Trường đã chấp nhận đề xuất',
    color: '#C2410C',
    tint: '#FFEDD5',
    icon: DescriptionOutlinedIcon,
  },
  {
    status: 'CONFIRMED',
    label: 'Đã xác nhận',
    helper: 'Chuyến tham quan đã chốt',
    color: '#047857',
    tint: '#D1FAE5',
    icon: CheckCircleOutlinedIcon,
  },
]

function formatDate(value) {
  if (!value) return 'Chưa xếp ngày'
  if (typeof value === 'string' && value.match(/^\d{4}-\d{2}-\d{2}$/)) {
    const [y, m, d] = value.split('-')
    return `${d}/${m}/${y}`
  }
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

function bookingName(booking) {
  return booking?.displayName || booking?.name || `Booking ${booking?.id?.slice(0, 8) || ''}`
}

function actionMeta(booking) {
  switch (booking.status) {
    case 'PENDING':
      return {
        title: 'Nhận & bắt đầu tư vấn',
        cta: 'Mở booking',
        color: 'info',
        priority: 1,
      }
    case 'IN_CONSULTATION':
      return {
        title: 'Tạo đề xuất cho trường',
        cta: 'Tạo đề xuất',
        color: 'warning',
        priority: 2,
        href: `/sales/bookings/${booking.id}/proposal/new`,
      }
    case 'PROPOSAL_SENT':
      return {
        title: booking.channel === 'OFFLINE' ? 'Theo dõi / tạo hợp đồng (offline)' : 'Theo dõi phản hồi trường',
        cta: booking.channel === 'OFFLINE' ? 'Mở hợp đồng' : 'Xem chi tiết',
        color: 'secondary',
        priority: 3,
        href:
          booking.channel === 'OFFLINE'
            ? `/sales/bookings/${booking.id}/contract/upload`
            : `/sales/bookings/${booking.id}`,
      }
    case 'ACCEPTED':
      return {
        title: 'Upload hợp đồng đã ký',
        cta: 'Upload hợp đồng',
        color: 'warning',
        priority: 1,
        href: `/sales/bookings/${booking.id}/contract/upload`,
      }
    case 'CONFIRMED': {
      const days = daysUntil(booking.desiredTourDate)
      return {
        title: days != null && days <= 7 ? 'Tour sắp diễn ra — kiểm tra chuẩn bị' : 'Tour đã xác nhận',
        cta: 'Xem chi tiết',
        color: days != null && days <= 3 ? 'error' : 'success',
        priority: days != null && days <= 3 ? 0 : 4,
      }
    }
    default:
      return {
        title: bookingStatusLabel(booking.status),
        cta: 'Mở',
        color: 'default',
        priority: 9,
      }
  }
}

function urgencyScore(booking) {
  const meta = actionMeta(booking)
  const days = daysUntil(booking.desiredTourDate)
  let score = meta.priority * 100
  if (days != null && days <= 7) score -= 50 - days
  if (booking.status === 'PENDING') score -= 10
  if (booking.status === 'ACCEPTED') score -= 15
  return score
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
        bgcolor: '#FFFFFF',
        p: 2.25,
        textAlign: 'left',
        cursor: onClick ? 'pointer' : 'default',
        transition: 'transform 180ms ease, box-shadow 180ms ease',
        '&:hover': onClick
          ? { boxShadow: '0 6px 18px rgba(15,23,42,.08)', transform: 'translateY(-2px)' }
          : undefined,
        '&:focus-visible': { outline: '3px solid #7DD3FC', outlineOffset: 2 },
      }}
    >
      <Stack direction="row" justifyContent="space-between" alignItems="flex-start" spacing={1.5}>
        <Box>
          <Typography color="text.secondary" variant="caption" sx={{ fontWeight: 700, letterSpacing: 0.3 }}>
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

function SectionHeader({ title, action }) {
  return (
    <Stack direction="row" alignItems="center" justifyContent="space-between" spacing={2}>
      <Typography variant="h6" sx={{ fontWeight: 800 }}>
        {title}
      </Typography>
      {action}
    </Stack>
  )
}

function SalesDashboardPage() {
  const navigate = useNavigate()
  const user = useAuthStore((state) => state.user)
  const [bookings, setBookings] = useState([])
  const [loading, setLoading] = useState(true)
  const [refreshing, setRefreshing] = useState(false)
  const [error, setError] = useState('')

  const load = useCallback(async ({ soft = false } = {}) => {
    if (soft) setRefreshing(true)
    else setLoading(true)
    setError('')
    try {
      const rows = await listBookings()
      setBookings(Array.isArray(rows) ? rows : [])
    } catch (err) {
      setError(err?.message || 'Không tải được dữ liệu dashboard.')
      setBookings([])
      toast.error(err?.message || 'Không tải được dữ liệu dashboard.')
    } finally {
      setLoading(false)
      setRefreshing(false)
    }
  }, [])

  useEffect(() => {
    load()
  }, [load])

  const overdueDealCount = useMemo(
    () =>
      bookings.filter(
        (booking) => SALES_OPEN_STATUSES.includes(booking?.status) && isStageOverdue(booking),
      ).length,
    [bookings],
  )

  const counts = useMemo(() => {
    const map = {}
    for (const booking of bookings) {
      const key = booking.status || 'UNKNOWN'
      map[key] = (map[key] || 0) + 1
    }
    return map
  }, [bookings])

  const actionItems = useMemo(() => {
    return bookings
      .filter((booking) => {
        if (ACTION_STATUSES.has(booking.status)) return true
        if (booking.status === 'CONFIRMED') {
          const days = daysUntil(booking.desiredTourDate)
          return days != null && days <= 7
        }
        return false
      })
      .sort((a, b) => urgencyScore(a) - urgencyScore(b))
      .slice(0, 8)
  }, [bookings])

  const funnel = useMemo(() => {
    return FUNNEL_STAGES.map((stage, index) => {
      const count = counts[stage.status] || 0
      const prev = index === 0 ? null : counts[FUNNEL_STAGES[index - 1].status] || 0
      const conversion =
        index === 0 || prev === 0 ? null : Math.round((count / prev) * 100)
      return { ...stage, count, conversion }
    })
  }, [counts])

  const maxFunnel = useMemo(
    () => Math.max(1, ...funnel.map((stage) => stage.count)),
    [funnel],
  )

  const recent = useMemo(
    () =>
      [...bookings]
        .sort((a, b) => new Date(b.createdAt || 0) - new Date(a.createdAt || 0))
        .slice(0, 8),
    [bookings],
  )

  if (loading) {
    return (
      <Paper
        variant="outlined"
        role="status"
        aria-live="polite"
        sx={{
          display: 'flex',
          flexDirection: 'column',
          alignItems: 'center',
          justifyContent: 'center',
          gap: 1.5,
          py: 12,
          px: 3,
          bgcolor: '#FFFFFF',
        }}
      >
        <CircularProgress size={40} thickness={4} sx={{ color: '#0369A1' }} />
        <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>
          Đang tải dashboard...
        </Typography>
        <Typography variant="body2" color="text.secondary">
          Vui lòng chờ trong giây lát
        </Typography>
      </Paper>
    )
  }

  if (error && bookings.length === 0) {
    return (
      <Paper
        variant="outlined"
        role="alert"
        sx={{
          display: 'flex',
          flexDirection: 'column',
          alignItems: 'center',
          justifyContent: 'center',
          gap: 1.5,
          py: 10,
          px: 3,
          bgcolor: '#FFFFFF',
        }}
      >
        <Typography variant="h6" sx={{ fontWeight: 800 }}>
          Không tải được dashboard
        </Typography>
        <Typography color="text.secondary" textAlign="center" maxWidth={420}>
          {error}
        </Typography>
        <Button
          size="small"
          variant="contained"
          startIcon={refreshing ? <CircularProgress size={14} color="inherit" /> : <ReplayOutlinedIcon sx={{ fontSize: 16 }} />}
          onClick={() => load({ soft: true })}
          disabled={refreshing}
          sx={{
            ...headerBtnSx,
            bgcolor: '#0F172A',
            color: '#FFFFFF',
            '&:hover': { bgcolor: '#1E293B' },
          }}
        >
          Thử lại
        </Button>
      </Paper>
    )
  }

  return (
    <Box sx={{ bgcolor: 'transparent' }}>
      <Stack spacing={3}>
        <Stack
          direction={{ xs: 'column', md: 'row' }}
          justifyContent="space-between"
          alignItems={{ xs: 'flex-start', md: 'center' }}
          spacing={2}
        >
          <Box>
            <Typography variant="overline" sx={{ color: '#0369A1', fontWeight: 800, letterSpacing: 1.2 }}>
              Nhân viên kinh doanh
            </Typography>
            <Typography variant="h5" fontWeight={800} sx={{ color: '#0F172A', mt: 0.5 }}>
              Xin chào{user?.fullName || user?.name ? `, ${displayPersonName(user.fullName || user.name)}` : ''}
            </Typography>
            <Typography color="text.secondary" sx={{ mt: 0.75, maxWidth: 560 }}>
              Theo dõi pipeline booking, ưu tiên việc cần làm và tạo booking cho trường chưa dùng hệ thống.
            </Typography>
          </Box>
          <Stack direction="row" spacing={1} flexWrap="wrap" useFlexGap alignItems="center">
            <Button
              size="small"
              variant="outlined"
              startIcon={refreshing ? <CircularProgress size={14} color="inherit" /> : <RefreshOutlinedIcon sx={{ fontSize: 16 }} />}
              onClick={() => load({ soft: true })}
              disabled={refreshing}
              sx={headerBtnSx}
            >
              Làm mới
            </Button>
            <Button
              size="small"
              variant="outlined"
              endIcon={<ArrowForwardIcon sx={{ fontSize: 16 }} />}
              onClick={() => navigate('/sales/bookings')}
              sx={headerBtnSx}
            >
              Xem tất cả
            </Button>
            <Button
              size="small"
              variant="contained"
              startIcon={<AddIcon sx={{ fontSize: 16 }} />}
              onClick={() => navigate('/sales/bookings/new')}
              sx={{
                ...headerBtnSx,
                bgcolor: '#0F172A',
                color: '#FFFFFF',
                borderColor: '#0F172A',
                '&:hover': { bgcolor: '#1E293B', borderColor: '#1E293B' },
              }}
            >
              Tạo booking offline
            </Button>
          </Stack>
        </Stack>

        {bookings.length === 0 ? (
          <Paper
            variant="outlined"
            sx={{
              py: 8,
              px: 3,
              textAlign: 'center',
              bgcolor: '#FFFFFF',
            }}
          >
            <AssignmentOutlinedIcon sx={{ fontSize: 40, color: 'text.secondary', mb: 1 }} />
            <Typography variant="h6" sx={{ fontWeight: 800 }}>
              Chưa có booking nào
            </Typography>
            <Typography color="text.secondary" sx={{ mt: 1, mb: 3, maxWidth: 420, mx: 'auto' }}>
              Tạo booking offline cho trường liên hệ qua điện thoại/email, hoặc chờ booking được phân từ kênh online.
            </Typography>
            <Button
              size="small"
              variant="contained"
              startIcon={<AddIcon sx={{ fontSize: 16 }} />}
              onClick={() => navigate('/sales/bookings/new')}
              sx={{
                ...headerBtnSx,
                bgcolor: '#0F172A',
                color: '#FFFFFF',
                '&:hover': { bgcolor: '#1E293B' },
              }}
            >
              Tạo booking offline
            </Button>
          </Paper>
        ) : (
          <>
            <Box
              sx={{
                display: 'grid',
                gap: 2,
                gridTemplateColumns: {
                  xs: '1fr',
                  sm: 'repeat(2, 1fr)',
                  lg: 'repeat(5, 1fr)',
                },
              }}
            >
              {KPI_DEFS.map((kpi) => (
                <MetricCard
                  key={kpi.status}
                  label={kpi.label}
                  value={counts[kpi.status] || 0}
                  helper={kpi.helper}
                  color={kpi.color}
                  tint={kpi.tint}
                  icon={kpi.icon}
                  onClick={() => navigate('/sales/bookings')}
                />
              ))}
            </Box>

            {overdueDealCount > 0 ? (
              <Alert severity="warning">
                {overdueDealCount} deal đang mở quá hạn SLA — ưu tiên xử lý trong queue.
              </Alert>
            ) : null}

            <Box
              sx={{
                display: 'grid',
                gap: 2.5,
                gridTemplateColumns: { xs: '1fr', lg: '1.4fr 1fr' },
                alignItems: 'start',
              }}
            >
              <Paper variant="outlined" sx={{ bgcolor: '#FFFFFF', overflow: 'hidden' }}>
                <Box sx={{ px: 2.5, py: 2, borderBottom: '1px solid', borderColor: 'divider' }}>
                  <SectionHeader
                    title="Việc cần làm"
                    action={
                      <Button size="small" endIcon={<ArrowForwardIcon />} onClick={() => navigate('/sales/bookings')}>
                        Queue
                      </Button>
                    }
                  />
                </Box>
                {actionItems.length === 0 ? (
                  <Box sx={{ p: 4, textAlign: 'center' }}>
                    <Typography color="text.secondary">Không có việc ưu tiên lúc này.</Typography>
                  </Box>
                ) : (
                  actionItems.map((booking) => {
                    const meta = actionMeta(booking)
                    const days = daysUntil(booking.desiredTourDate)
                    return (
                      <Box
                        key={booking.id}
                        sx={{
                          display: 'grid',
                          gridTemplateColumns: { xs: '1fr', md: '1fr auto' },
                          gap: 1.5,
                          alignItems: 'center',
                          px: 2.5,
                          py: 2,
                          borderBottom: '1px solid',
                          borderColor: 'divider',
                          '&:last-child': { borderBottom: 0 },
                        }}
                      >
                        <Box>
                          <Stack direction="row" spacing={1} alignItems="center" flexWrap="wrap" useFlexGap>
                            <Typography fontWeight={700}>{bookingName(booking)}</Typography>
                            {booking.channel === 'OFFLINE' ? (
                              <Chip size="small" label="Offline" color="warning" variant="outlined" />
                            ) : null}
                            <Chip size="small" label={bookingStatusLabel(booking.status)} color={meta.color} />
                          </Stack>
                          <Typography color="text.secondary" variant="body2" sx={{ mt: 0.75 }}>
                            {meta.title}
                            {' · '}
                            {formatDate(booking.desiredTourDate)}
                            {days != null && days <= 7 ? ` · còn ${days} ngày` : ''}
                            {booking.expectedStudentCount ? ` · ${booking.expectedStudentCount} HS / ${booking.expectedTeacherCount ?? 0} GV / ${booking.expectedParentCount ?? 0} PH` : ''}
                          </Typography>
                        </Box>
                        <Button
                          size="small"
                          variant="outlined"
                          endIcon={<ArrowForwardIcon />}
                          onClick={() => navigate(meta.href || `/sales/bookings/${booking.id}`)}
                        >
                          {meta.cta}
                        </Button>
                      </Box>
                    )
                  })
                )}
              </Paper>

              <Paper variant="outlined" sx={{ bgcolor: '#FFFFFF', p: 2.5 }}>
                <SectionHeader title="Pipeline bán hàng" />
                <Typography color="text.secondary" variant="body2" sx={{ mt: 0.5, mb: 2.5 }}>
                  Phân bố theo giai đoạn hiện tại (không phải lịch sử chuyển đổi).
                </Typography>
                <Stack spacing={2}>
                  {funnel.map((stage) => (
                    <Box key={stage.status}>
                      <Stack direction="row" justifyContent="space-between" alignItems="baseline" spacing={1}>
                        <Typography fontWeight={700} variant="body2">
                          {stage.label}
                        </Typography>
                        <Typography variant="body2" color="text.secondary">
                          {stage.count}
                          {stage.conversion != null ? ` · ${stage.conversion}% so với bước trước` : ''}
                        </Typography>
                      </Stack>
                      <LinearProgress
                        variant="determinate"
                        value={(stage.count / maxFunnel) * 100}
                        sx={{
                          mt: 1,
                          height: 10,
                          borderRadius: 999,
                          bgcolor: '#E2E8F0',
                          '& .MuiLinearProgress-bar': {
                            borderRadius: 999,
                            bgcolor: '#0369A1',
                          },
                        }}
                      />
                    </Box>
                  ))}
                </Stack>
              </Paper>
            </Box>

            <Paper variant="outlined" sx={{ bgcolor: '#FFFFFF', overflow: 'hidden' }}>
              <Box sx={{ px: 2.5, py: 2, borderBottom: '1px solid', borderColor: 'divider' }}>
                <SectionHeader
                  title="Booking gần đây"
                  action={
                    <Button size="small" endIcon={<ArrowForwardIcon />} onClick={() => navigate('/sales/bookings')}>
                      Tất cả
                    </Button>
                  }
                />
              </Box>
              {recent.map((booking) => (
                <Box
                  key={booking.id}
                  component="button"
                  type="button"
                  onClick={() => navigate(`/sales/bookings/${booking.id}`)}
                  sx={{
                    width: '100%',
                    display: 'grid',
                    gridTemplateColumns: {
                      xs: '1fr',
                      md: 'minmax(180px,1.5fr) 140px minmax(150px, auto) 120px auto',
                    },
                    alignItems: 'center',
                    gap: { xs: 1, md: 2 },
                    px: 2.5,
                    py: 1.75,
                    border: 0,
                    borderBottom: '1px solid',
                    borderColor: 'divider',
                    bgcolor: 'transparent',
                    textAlign: 'left',
                    cursor: 'pointer',
                    transition: 'background-color 150ms ease',
                    '&:hover': { bgcolor: '#F8FAFC' },
                    '&:last-child': { borderBottom: 0 },
                    '&:focus-visible': { outline: '3px solid #7DD3FC', outlineOffset: -3 },
                  }}
                >
                  <Box>
                    <Typography fontWeight={700}>{bookingName(booking)}</Typography>
                    <Typography color="text.secondary" variant="caption">
                      {booking.id?.slice(0, 8)}
                      {booking.channel === 'OFFLINE' ? ' · Offline' : ''}
                    </Typography>
                  </Box>
                  <Chip size="small" label={bookingStatusLabel(booking.status)} />
                  <Typography variant="body2" sx={{ whiteSpace: 'nowrap' }}>
                    {booking.expectedStudentCount ?? '—'} HS / {booking.expectedTeacherCount ?? '—'} GV / {booking.expectedParentCount ?? '—'} PH
                  </Typography>
                  <Typography variant="body2" color="text.secondary">
                    {formatDate(booking.desiredTourDate)}
                  </Typography>
                  <Typography
                    variant="body2"
                    sx={{ color: '#0369A1', fontWeight: 700, justify: { xs: 'none', md: 'block' }, textAlign: 'right' }}
                  >
                    Chi tiết →
                  </Typography>
                </Box>
              ))}
            </Paper>
          </>
        )}

        {error ? <Alert severity="warning">{error}</Alert> : null}
      </Stack>
    </Box>
  )
}

export default SalesDashboardPage
