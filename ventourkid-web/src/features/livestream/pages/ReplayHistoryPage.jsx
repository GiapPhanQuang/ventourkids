import {
  Box,
  Breadcrumbs,
  Button,
  Chip,
  CircularProgress,
  Grid,
  Link,
  Paper,
  Stack,
  Typography,
} from '@mui/material'
import { useParams, useNavigate, Link as RouterLink } from 'react-router-dom'
import ArrowBackOutlinedIcon from '@mui/icons-material/ArrowBackOutlined'
import VideocamOffOutlinedIcon from '@mui/icons-material/VideocamOffOutlined'
import OndemandVideoOutlinedIcon from '@mui/icons-material/OndemandVideoOutlined'
import dayjs from 'dayjs'
import duration from 'dayjs/plugin/duration'
import relativeTime from 'dayjs/plugin/relativeTime'
import 'dayjs/locale/vi'
import { useReplaySessions } from '../hooks/useReplaySessions'
import ReplayCard from '../components/ReplayCard'

dayjs.extend(duration)
dayjs.extend(relativeTime)
dayjs.locale('vi')

/**
 * Định dạng thời lượng từ giây → "1g 23p 45g"
 */
function formatDuration(seconds) {
  if (!seconds || seconds < 0) return '--:--'
  const d = dayjs.duration(seconds, 'seconds')
  const h = Math.floor(d.asHours())
  const m = d.minutes()
  const s = d.seconds()
  if (h > 0) return `${h}g ${m.toString().padStart(2, '0')}p ${s.toString().padStart(2, '0')}g`
  return `${m.toString().padStart(2, '0')}p ${s.toString().padStart(2, '0')}g`
}

/**
 * ReplayHistoryPage — W-LS-03
 * Danh sách tất cả phiên livestream đã kết thúc của một tour (VOD Replay)
 * Route: /tours/:tourId/livestream/history
 */
export default function ReplayHistoryPage() {
  const { tourId } = useParams()
  const navigate = useNavigate()
  const { data: sessions = [], isLoading, isError, refetch } = useReplaySessions(tourId)

  return (
    <Box>
      {/* ── Breadcrumb & Back ──────────────────────────────────────────────── */}
      <Stack direction="row" sx={{ alignItems: 'center', gap: 1, mb: 3 }}>
        <Button
          aria-label="Quay lại"
          onClick={() => navigate(-1)}
          size="small"
          startIcon={<ArrowBackOutlinedIcon />}
          sx={{ color: 'text.secondary', minWidth: 0, px: 1 }}
        >
          Quay lại
        </Button>
        <Breadcrumbs sx={{ flex: 1 }}>
          <Link component={RouterLink} to="/dashboard" underline="hover" sx={{ fontSize: 13 }}>
            Dashboard
          </Link>
          <Link component={RouterLink} to="/tours" underline="hover" sx={{ fontSize: 13 }}>
            Tours
          </Link>
          <Link
            component={RouterLink}
            to={`/tours/${tourId}/livestream`}
            underline="hover"
            sx={{ fontSize: 13 }}
          >
            Livestream
          </Link>
          <Typography color="text.primary" sx={{ fontSize: 13, fontWeight: 600 }}>
            Lịch sử phát sóng
          </Typography>
        </Breadcrumbs>
      </Stack>

      {/* ── Header ────────────────────────────────────────────────────────── */}
      <Stack direction="row" spacing={1.5} alignItems="center" sx={{ mb: 0.5 }}>
        <OndemandVideoOutlinedIcon sx={{ color: '#4299E1', fontSize: 24 }} />
        <Typography sx={{ fontSize: 22, fontWeight: 800, letterSpacing: '-0.5px' }}>
          Lịch sử phát sóng
        </Typography>
        {!isLoading && (
          <Chip
            label={`${sessions.length} phiên`}
            size="small"
            sx={{ bgcolor: '#EBF8FF', color: '#2B6CB0', fontWeight: 700, fontSize: 12 }}
          />
        )}
      </Stack>
      <Typography color="text.secondary" sx={{ fontSize: 13, mb: 3 }}>
        Xem lại các phiên livestream đã kết thúc. Click vào phiên để xem video ghi hình.
      </Typography>

      {/* ── Loading ───────────────────────────────────────────────────────── */}
      {isLoading && (
        <Stack alignItems="center" sx={{ py: 8 }}>
          <CircularProgress size={36} sx={{ color: '#4299E1' }} />
          <Typography color="text.secondary" sx={{ fontSize: 13, mt: 2 }}>
            Đang tải danh sách…
          </Typography>
        </Stack>
      )}

      {/* ── Error ─────────────────────────────────────────────────────────── */}
      {isError && !isLoading && (
        <Paper
          elevation={0}
          sx={{
            border: '1px solid',
            borderColor: 'error.light',
            borderRadius: 2,
            p: 4,
            textAlign: 'center',
          }}
        >
          <Typography sx={{ color: 'error.main', fontWeight: 600, mb: 1 }}>
            Không thể tải danh sách phiên
          </Typography>
          <Button onClick={() => refetch()} size="small" variant="outlined" color="error">
            Thử lại
          </Button>
        </Paper>
      )}

      {/* ── Empty ─────────────────────────────────────────────────────────── */}
      {!isLoading && !isError && sessions.length === 0 && (
        <Paper
          elevation={0}
          sx={{
            border: '1px solid',
            borderColor: 'divider',
            borderRadius: 2,
            py: 10,
            textAlign: 'center',
          }}
        >
          <VideocamOffOutlinedIcon sx={{ color: 'text.disabled', fontSize: 56, mb: 2 }} />
          <Typography sx={{ color: 'text.secondary', fontSize: 15, fontWeight: 600, mb: 0.5 }}>
            Chưa có phiên phát sóng nào được ghi hình
          </Typography>
          <Typography color="text.disabled" sx={{ fontSize: 13 }}>
            Sau khi Tour Guide kết thúc livestream, video sẽ xuất hiện tại đây.
          </Typography>
        </Paper>
      )}

      {/* ── Session Cards ─────────────────────────────────────────────────── */}
      {!isLoading && !isError && sessions.length > 0 && (
        <Grid container spacing={2.5}>
          {sessions.map((session) => (
            <Grid item xs={12} sm={6} lg={4} key={session.id}>
              <ReplayCard session={session} tourId={tourId} />
            </Grid>
          ))}
        </Grid>
      )}
    </Box>
  )
}


