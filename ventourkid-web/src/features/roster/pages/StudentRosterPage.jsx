import { useCallback, useEffect, useMemo, useState } from 'react'
import {
  Alert,
  Box,
  Button,
  CircularProgress,
  FormControl,
  InputLabel,
  MenuItem,
  Paper,
  Select,
  Stack,
  Typography,
} from '@mui/material'
import RefreshOutlinedIcon from '@mui/icons-material/RefreshOutlined'
import { toast } from 'sonner'

import AppPageHeader from '../../../shared/components/AppPageHeader'
import { listBookings } from '../../booking/api/bookingApi'
import { getOperationPlanByBooking } from '../../operation-plan/api/operationPlanApi'
import VehiclesTab from '../../operation-plan/components/VehiclesTab'
import AccompanyingTab from '../../operation-plan/components/AccompanyingTab'
import { rosterApi } from '../api/rosterApi'

function bookingLabel(booking) {
  if (!booking) return ''
  return booking.displayName || booking.name || booking.code || booking.bookingCode || `Booking ${booking.id?.slice(0, 8) || ''}`
}

/**
 * School mode reuses the operator's vehicle-roster view.  It deliberately enables
 * import but never passes operation-plan editing privileges to the shared component.
 */
function StudentRosterPage() {
  const [bookings, setBookings] = useState([])
  const [bookingId, setBookingId] = useState('')
  const [plan, setPlan] = useState(null)
  const [accompanying, setAccompanying] = useState([])
  const [stats, setStats] = useState({ totalActive: 0, faceEnrolledCount: 0 })
  const [loading, setLoading] = useState(true)
  const selectedBooking = useMemo(() => bookings.find((item) => item.id === bookingId) || null, [bookings, bookingId])

  const loadBookings = useCallback(async () => {
    setLoading(true)
    try {
      const rows = await listBookings()
      const sorted = [...rows].sort((a, b) => new Date(b.createdAt || 0) - new Date(a.createdAt || 0))
      setBookings(sorted)
      setBookingId((current) => current || sorted[0]?.id || '')
    } catch (error) {
      toast.error(error?.message || 'Không thể tải danh sách booking.')
    } finally {
      setLoading(false)
    }
  }, [])

  const loadRoster = useCallback(async () => {
    if (!bookingId) {
      setPlan(null)
      setAccompanying([])
      setStats({ totalActive: 0, faceEnrolledCount: 0 })
      return
    }
    setLoading(true)
    try {
      const [operationPlan, students, adults] = await Promise.all([
        getOperationPlanByBooking(bookingId),
        rosterApi.listStudents(bookingId, { status: 'ACTIVE', page: 0, size: 1 }),
        rosterApi.listAccompanying(bookingId, { status: 'ACTIVE' }),
      ])
      setPlan(operationPlan)
      setAccompanying(adults || [])
      setStats({
        totalActive: students.totalActive ?? 0,
        faceEnrolledCount: students.faceEnrolledCount ?? 0,
      })
    } catch (error) {
      setPlan(null)
      toast.error(error?.message || 'Không thể tải danh sách phân xe.')
    } finally {
      setLoading(false)
    }
  }, [bookingId])

  useEffect(() => { void loadBookings() }, [loadBookings])
  useEffect(() => { void loadRoster() }, [loadRoster])

  return (
    <Box sx={{ p: { xs: 2, md: 3 } }}>
      <AppPageHeader
        title="Danh sách học sinh & phân xe"
        description="Import danh sách và theo dõi học sinh theo từng xe. Việc điều phối xe, HDV và thiết bị do operator thực hiện."
        action={
          <Button
            variant="outlined"
            startIcon={loading ? <CircularProgress size={16} color="inherit" /> : <RefreshOutlinedIcon />}
            onClick={loadRoster}
            disabled={loading || !bookingId}
          >
            {loading ? 'Đang tải...' : 'Làm mới'}
          </Button>
        }
      />
      <Stack spacing={2.5}>
        <Paper variant="outlined" sx={{ p: 2 }}>
          <FormControl fullWidth size="small" disabled={loading && bookings.length === 0}>
            <InputLabel id="school-roster-booking-label">Booking</InputLabel>
            <Select
              labelId="school-roster-booking-label"
              label="Booking"
              value={bookingId}
              onChange={(event) => setBookingId(event.target.value)}
            >
              {bookings.map((booking) => (
                <MenuItem key={booking.id} value={booking.id}>
                  {bookingLabel(booking)}
                </MenuItem>
              ))}
            </Select>
          </FormControl>
        </Paper>

        {loading ? (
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
              py: 10,
              px: 3,
            }}
          >
            <CircularProgress size={40} thickness={4} sx={{ color: 'primary.main' }} />
            <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>
              Đang tải dữ liệu...
            </Typography>
            <Typography variant="body2" color="text.secondary">
              Vui lòng chờ trong giây lát
            </Typography>
          </Paper>
        ) : null}

        {!loading && !bookingId ? (
          <Alert severity="info">Chưa có booking để hiển thị danh sách phân xe.</Alert>
        ) : null}
        {!loading && bookingId && !plan ? (
          <Alert severity="info">Booking này chưa có kế hoạch điều hành để hiển thị phân xe.</Alert>
        ) : null}
        {!loading && plan ? (
          <>
            <VehiclesTab
              plan={plan}
              booking={selectedBooking}
              accompanying={accompanying}
              studentTotalActive={stats.totalActive}
              faceEnrolledCount={stats.faceEnrolledCount}
              canEdit={false}
              canImport={!plan.rosterLockedAt}
              reload={loadRoster}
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
                reload={loadRoster}
              />
            </Paper>
          </>
        ) : null}
      </Stack>
    </Box>
  )
}

export default StudentRosterPage
