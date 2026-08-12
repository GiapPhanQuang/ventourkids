import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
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
import { USER_ROLES, getUserRole } from '../../auth/accessControl'
import { useAuthStore } from '../../auth/store/authStore'
import { bookingStatusLabel } from '../../booking/constants'
import { listBookings } from '../../booking/api/bookingApi'
import { getOperationPlanByBooking } from '../../operation-plan/api/operationPlanApi'
import VehiclesTab from '../../operation-plan/components/VehiclesTab'
import AccompanyingTab from '../../operation-plan/components/AccompanyingTab'
import { listPublicTourPackages } from '../../tourpackage/api/publicTourPackageApi'
import { rosterApi } from '../api/rosterApi'

const SCHOOL_ROSTER_STATUSES = new Set(['CONFIRMED', 'ONGOING', 'COMPLETED'])

function formatTourDate(value) {
  if (!value) return null
  const raw = String(value)
  if (/^\d{4}-\d{2}-\d{2}/.test(raw)) {
    const [y, m, d] = raw.slice(0, 10).split('-')
    return `${d}/${m}/${y}`
  }
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return raw
  return date.toLocaleDateString('vi-VN')
}

function toId(value) {
  return value == null ? '' : String(value)
}

function bookingLabel(booking, packageNameById = {}) {
  if (!booking) return ''
  const packageId = toId(booking.tourPackageId)
  const packageName = packageNameById[packageId] || booking.tourPackageName || null
  const tourDate = formatTourDate(booking.desiredTourDate)
  const status = bookingStatusLabel(booking.status)
  return [
    packageName || booking.displayName || 'Gói tour chưa xác định',
    tourDate ? `Ngày ${tourDate}` : null,
    status || null,
  ]
    .filter(Boolean)
    .join(' · ')
}

function isSchoolRosterBooking(booking) {
  if (!booking || booking.channel === 'OFFLINE') return false
  if (!SCHOOL_ROSTER_STATUSES.has(booking.status)) return false
  return Boolean(booking.tourPackageId && booking.desiredTourDate)
}

function StudentRosterPage() {
  const user = useAuthStore((state) => state.user)
  const isSchoolRepresentative = getUserRole(user) === USER_ROLES.SCHOOL_REPRESENTATIVE

  const [bookings, setBookings] = useState([])
  const [packageNameById, setPackageNameById] = useState({})
  const [bookingId, setBookingId] = useState('')
  const [plan, setPlan] = useState(null)
  const [accompanying, setAccompanying] = useState([])
  const [stats, setStats] = useState({ totalActive: 0, faceEnrolledCount: 0 })
  const [bookingsLoading, setBookingsLoading] = useState(true)
  const [rosterLoading, setRosterLoading] = useState(false)

  const mountedRef = useRef(true)

  const selectedBooking = useMemo(
    () => bookings.find((item) => toId(item.id) === toId(bookingId)) || null,
    [bookings, bookingId],
  )

  const selectedDisplayLabel = useMemo(() => {
    if (selectedBooking) return bookingLabel(selectedBooking, packageNameById)
    if (plan?.tourName) {
      const dateText = formatTourDate(plan.plannedDate)
      return [plan.tourName, dateText ? `Ngày ${dateText}` : null].filter(Boolean).join(' · ')
    }
    return ''
  }, [selectedBooking, packageNameById, plan])

  useEffect(() => {
    mountedRef.current = true
    return () => {
      mountedRef.current = false
    }
  }, [])

  const loadBookings = useCallback(async () => {
    setBookingsLoading(true)
    try {
      const rows = await listBookings()
      if (!mountedRef.current) return

      const scopedRows = isSchoolRepresentative
        ? (rows || []).filter(isSchoolRosterBooking)
        : (rows || [])

      const sorted = [...scopedRows]
        .map((booking) => ({ ...booking, id: toId(booking.id) }))
        .sort((a, b) => {
          const dateA = new Date(a.desiredTourDate || a.createdAt || 0).getTime()
          const dateB = new Date(b.desiredTourDate || b.createdAt || 0).getTime()
          return dateB - dateA
        })

      setBookings(sorted)
      setBookingId((current) => {
        const currentId = toId(current)
        if (currentId && sorted.some((item) => toId(item.id) === currentId)) return currentId
        return toId(sorted[0]?.id)
      })

      listPublicTourPackages()
        .then((packages) => {
          if (!mountedRef.current) return
          const names = Object.fromEntries(
            (packages || [])
              .filter((pkg) => pkg?.id)
              .map((pkg) => [toId(pkg.id), pkg.name || pkg.title || '']),
          )
          setPackageNameById(names)
        })
        .catch(() => {})
    } catch (error) {
      if (!mountedRef.current) return
      setBookings([])
      setBookingId('')
      toast.error(error?.message || 'Không thể tải danh sách booking.')
    } finally {
      setBookingsLoading(false)
    }
  }, [isSchoolRepresentative])

  const loadRoster = useCallback(async (id) => {
    const targetId = toId(id)
    if (!targetId) {
      setPlan(null)
      setAccompanying([])
      setStats({ totalActive: 0, faceEnrolledCount: 0 })
      setRosterLoading(false)
      return
    }

    setRosterLoading(true)
    try {
      const [operationPlan, students, adults] = await Promise.all([
        getOperationPlanByBooking(targetId).catch(() => null),
        rosterApi.listStudents(targetId, { status: 'ACTIVE', page: 0, size: 1 }),
        rosterApi.listAccompanying(targetId, { status: 'ACTIVE' }),
      ])
      if (!mountedRef.current) return
      setPlan(operationPlan)
      setAccompanying(adults || [])
      setStats({
        totalActive: students.totalActive ?? 0,
        faceEnrolledCount: students.faceEnrolledCount ?? 0,
      })
    } catch (error) {
      if (!mountedRef.current) return
      setPlan(null)
      setAccompanying([])
      setStats({ totalActive: 0, faceEnrolledCount: 0 })
      toast.error(error?.message || 'Không thể tải danh sách phân xe.')
    } finally {
      setRosterLoading(false)
    }
  }, [])

  useEffect(() => {
    void loadBookings()
  }, [loadBookings])

  useEffect(() => {
    void loadRoster(bookingId)
  }, [bookingId, loadRoster])

  const handleSelectBooking = (event) => {
    const nextId = toId(event.target.value)
    setBookingId(nextId)
  }

  const emptyMessage = isSchoolRepresentative
    ? 'Không có booking có gói tour và ngày diễn ra'
    : 'Chưa có booking'

  return (
    <Box sx={{ p: { xs: 2, md: 3 } }}>
      <AppPageHeader
        title="Danh sách học sinh & phân xe"
        description={
          isSchoolRepresentative
            ? 'Chọn booking có gói tour và ngày diễn ra của trường để import danh sách / theo dõi phân xe.'
            : 'Import danh sách và theo dõi học sinh theo từng xe. Việc điều phối xe, HDV và thiết bị do operator thực hiện.'
        }
        action={
          <span data-i18n-ignore="true">
            <Button
              variant="outlined"
              startIcon={
                bookingsLoading || rosterLoading
                  ? <CircularProgress size={16} color="inherit" />
                  : <RefreshOutlinedIcon />
              }
              onClick={() => {
                void loadBookings()
                void loadRoster(bookingId)
              }}
              disabled={bookingsLoading || rosterLoading}
            >
              {bookingsLoading || rosterLoading ? 'Đang tải...' : 'Làm mới'}
            </Button>
          </span>
        }
      />

      <Stack spacing={2.5}>
        <Paper variant="outlined" sx={{ p: 2 }} data-i18n-ignore="true">
          <FormControl fullWidth size="small" variant="outlined">
            <InputLabel id="school-roster-booking-label" shrink>
              Booking
            </InputLabel>
            <Select
              labelId="school-roster-booking-label"
              label="Booking"
              notched
              value={bookingId || ''}
              onChange={handleSelectBooking}
              disabled={bookings.length === 0}
              displayEmpty
              renderValue={(selected) => {
                if (selected) {
                  return selectedDisplayLabel
                    || (selectedBooking ? bookingLabel(selectedBooking, packageNameById) : '')
                    || 'Gói tour đã chọn'
                }
                if (bookingsLoading && bookings.length === 0) return 'Đang tải danh sách booking...'
                if (bookings.length === 0) return emptyMessage
                return 'Chọn gói tour'
              }}
            >
              {bookings.map((booking) => {
                const id = toId(booking.id)
                return (
                  <MenuItem key={id} value={id}>
                    {bookingLabel(booking, packageNameById)}
                  </MenuItem>
                )
              })}
            </Select>
          </FormControl>
        </Paper>

        {rosterLoading && !plan ? (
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

        {!bookingsLoading && bookings.length === 0 ? (
          <Alert severity="info">
            {isSchoolRepresentative
              ? 'Chưa có booking phù hợp: cần có gói tour, ngày diễn ra, và trạng thái Đã xác nhận / Đang diễn ra / Hoàn thành.'
              : 'Chưa có booking để hiển thị danh sách phân xe.'}
          </Alert>
        ) : null}

        {!rosterLoading && bookingId && !plan ? (
          <Alert severity="info">Booking này chưa có kế hoạch điều hành để hiển thị phân xe.</Alert>
        ) : null}

        {plan ? (
          <>
            <VehiclesTab
              plan={plan}
              booking={selectedBooking}
              accompanying={accompanying}
              studentTotalActive={stats.totalActive}
              faceEnrolledCount={stats.faceEnrolledCount}
              canEdit={false}
              canImport={!plan.rosterLockedAt}
              reload={() => loadRoster(bookingId)}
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
                reload={() => loadRoster(bookingId)}
              />
            </Paper>
          </>
        ) : null}
      </Stack>
    </Box>
  )
}

export default StudentRosterPage
