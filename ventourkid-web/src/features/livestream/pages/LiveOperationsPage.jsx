import { Box, Button, Chip, CircularProgress, Divider, Paper, Stack, Typography } from '@mui/material'
import RefreshOutlinedIcon from '@mui/icons-material/RefreshOutlined'
import VideocamOutlinedIcon from '@mui/icons-material/VideocamOutlined'
import LiveTvOutlinedIcon from '@mui/icons-material/LiveTvOutlined'
import { useLivestreamSessions } from '../hooks/useLivestreamSessions'
import LivestreamRow from '../components/LivestreamRow'

// ─── Mock data khi chưa có API ──────────────────────────────────────────────
const MOCK_SESSIONS = [
  {
    id: 'sess-001',
    tourId: 'tour-abc-001',
    tourName: 'Science Museum Discovery',
    guideName: 'Trần Văn B',
    startedAt: new Date(Date.now() - 12 * 60 * 1000).toISOString(),
    viewerCount: 42,
    status: 'LIVE',
  },
  {
    id: 'sess-002',
    tourId: 'tour-abc-002',
    tourName: 'Adventure Park Exploration',
    guideName: 'Lê Thị C',
    startedAt: new Date(Date.now() - 5 * 60 * 1000).toISOString(),
    viewerCount: 18,
    status: 'LIVE',
  },
  {
    id: 'sess-003',
    tourId: 'tour-abc-003',
    tourName: 'Hà Nội Heritage Walk',
    guideName: 'Nguyễn Văn A',
    startedAt: new Date(Date.now() - 31 * 60 * 1000).toISOString(),
    viewerCount: 7,
    status: 'LIVE',
  },
]

/**
 * LiveOperationsPage — W-LS-01
 * Hiển thị danh sách tất cả Livestream đang chạy
 * Route: /operations/live
 * Actor: Admin, Tour Manager
 * Spec: KTBMS-MEDIA-UI-001 §6.1
 */
export default function LiveOperationsPage() {
  const { data, isLoading, isError, refetch, isFetching } = useLivestreamSessions()

  // Sử dụng mock khi API chưa sẵn sàng (error hoặc empty với mock enabled)
  const useMock = isError || (Array.isArray(data) && data.length === 0 && !isLoading)
  const sessions = useMock ? MOCK_SESSIONS : (data ?? [])

  const totalViewers = sessions.reduce((acc, s) => acc + (s.viewerCount ?? 0), 0)

  return (
    <Box>
      {/* ── Header ─────────────────────────────────────────────────────────── */}
      <Stack direction="row" sx={{ alignItems: 'flex-start', mb: 3, flexWrap: 'wrap', gap: 1.5 }}>
        <Box sx={{ flex: 1, minWidth: 0 }}>
          <Stack direction="row" spacing={1.5} alignItems="center" sx={{ mb: 0.5 }}>
            <LiveTvOutlinedIcon sx={{ color: '#E53E3E', fontSize: 22 }} />
            <Typography sx={{ fontSize: 22, fontWeight: 800, letterSpacing: '-0.5px' }}>
              Live Operations
            </Typography>
          </Stack>
          <Typography color="text.secondary" sx={{ fontSize: 13 }}>
            Theo dõi và giám sát tất cả phiên livestream đang diễn ra trên nền tảng.
          </Typography>
        </Box>

        <Button
          aria-label="Làm mới danh sách"
          disabled={isFetching}
          onClick={() => refetch()}
          size="small"
          startIcon={isFetching ? <CircularProgress size={14} /> : <RefreshOutlinedIcon />}
          variant="outlined"
        >
          Làm mới
        </Button>
      </Stack>

      {/* ── Stats row ──────────────────────────────────────────────────────── */}
      <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2} sx={{ mb: 3 }}>
        {[
          {
            label: 'Phiên đang LIVE',
            value: sessions.length,
            color: '#E53E3E',
            bg: '#FFF5F5',
          },
          {
            label: 'Tổng người xem',
            value: totalViewers.toLocaleString('vi-VN'),
            color: '#2B6CB0',
            bg: '#EBF8FF',
          },
        ].map(({ label, value, color, bg }) => (
          <Paper
            elevation={0}
            key={label}
            sx={{
              border: '1px solid',
              borderColor: 'divider',
              borderRadius: 2,
              flex: 1,
              p: 2.5,
            }}
          >
            <Typography sx={{ color: 'text.secondary', fontSize: 12, fontWeight: 600, mb: 0.5, textTransform: 'uppercase', letterSpacing: 0.8 }}>
              {label}
            </Typography>
            <Typography sx={{ color, fontSize: 32, fontWeight: 800, lineHeight: 1 }}>
              {value}
            </Typography>
          </Paper>
        ))}

        {/* Live indicator */}
        <Paper
          elevation={0}
          sx={{
            alignItems: 'center',
            border: '1px solid #FED7D7',
            borderRadius: 2,
            display: 'flex',
            flex: 1,
            flexDirection: 'column',
            gap: 0.5,
            justifyContent: 'center',
            p: 2.5,
            bgcolor: '#FFF5F5',
          }}
        >
          <Typography sx={{ color: 'text.secondary', fontSize: 12, fontWeight: 600, textTransform: 'uppercase', letterSpacing: 0.8 }}>
            Cập nhật tự động
          </Typography>
          <Chip
            color="success"
            label="Mỗi 15 giây"
            size="small"
            sx={{ fontSize: 11, fontWeight: 700 }}
          />
        </Paper>
      </Stack>

      {/* ── Active Livestreams ─────────────────────────────────────────────── */}
      <Paper
        elevation={0}
        sx={{
          border: '1px solid',
          borderColor: 'divider',
          borderRadius: 2,
          overflow: 'hidden',
        }}
      >
        {/* Panel header */}
        <Stack
          direction="row"
          sx={{
            alignItems: 'center',
            bgcolor: '#0F1C2C',
            gap: 1.5,
            px: 2.5,
            py: 1.75,
          }}
        >
          <VideocamOutlinedIcon sx={{ color: '#90A4BC', fontSize: 18 }} />
          <Typography sx={{ color: '#FFFFFF', fontSize: 14, fontWeight: 700 }}>
            Active Livestreams
          </Typography>
          <Chip
            label={sessions.length}
            size="small"
            sx={{
              bgcolor: '#E53E3E',
              color: '#FFFFFF',
              fontSize: 11,
              fontWeight: 700,
              height: 20,
              '& .MuiChip-label': { px: 1 },
            }}
          />
          {useMock && (
            <Chip
              label="Demo data"
              size="small"
              sx={{ fontSize: 10, ml: 'auto', opacity: 0.7 }}
              variant="outlined"
            />
          )}
        </Stack>

        <Divider />

        {/* Loading */}
        {isLoading && (
          <Stack alignItems="center" sx={{ py: 6 }}>
            <CircularProgress size={32} sx={{ color: '#E53E3E' }} />
            <Typography color="text.secondary" sx={{ fontSize: 13, mt: 1.5 }}>
              Đang tải danh sách livestream…
            </Typography>
          </Stack>
        )}

        {/* Sessions list */}
        {!isLoading && (
          <Stack spacing={0}>
            {sessions.length === 0 ? (
              <Box sx={{ py: 8, textAlign: 'center' }}>
                <LiveTvOutlinedIcon sx={{ color: 'text.disabled', fontSize: 48, mb: 1.5 }} />
                <Typography sx={{ color: 'text.secondary', fontSize: 14, fontWeight: 600 }}>
                  Không có phiên livestream nào đang diễn ra
                </Typography>
                <Typography color="text.disabled" sx={{ fontSize: 12, mt: 0.5 }}>
                  Khi Tour Guide bắt đầu phát sóng, danh sách sẽ hiển thị tại đây.
                </Typography>
              </Box>
            ) : (
              <Box sx={{ p: 2 }}>
                <Stack spacing={1.5}>
                  {sessions.map((session) => (
                    <LivestreamRow key={session.id} session={session} />
                  ))}
                </Stack>
              </Box>
            )}
          </Stack>
        )}
      </Paper>

      {/* ── Usage note ─────────────────────────────────────────────────────── */}
      <Box sx={{ mt: 2 }}>
        <Typography color="text.disabled" sx={{ fontSize: 11 }}>
          * Nhấn vào tên tour hoặc nút "Xem" để mở màn hình xem Livestream đầy đủ.
          Nút "Dừng Stream" chỉ hiển thị cho Admin và Tour Manager trong trang xem chi tiết.
        </Typography>
      </Box>
    </Box>
  )
}
