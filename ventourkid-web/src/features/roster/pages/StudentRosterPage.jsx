import { useCallback, useEffect, useMemo, useState } from 'react'
import {
  Alert,
  Box,
  Button,
  Chip,
  FormControl,
  InputLabel,
  MenuItem,
  Paper,
  Select,
  Stack,
  Typography,
} from '@mui/material'
import EventOutlinedIcon from '@mui/icons-material/EventOutlined'
import GroupsOutlinedIcon from '@mui/icons-material/GroupsOutlined'
import RefreshOutlinedIcon from '@mui/icons-material/RefreshOutlined'
import UploadFileIcon from '@mui/icons-material/UploadFile'
import BookmarkBorderOutlinedIcon from '@mui/icons-material/BookmarkBorderOutlined'
import { toast } from 'sonner'

import AppPageHeader from '../../../shared/components/AppPageHeader'
import { listBookings } from '../../booking/api/bookingApi'
import { rosterApi } from '../api/rosterApi'
import RosterImportModal from '../components/RosterImportModal'
import RosterSummaryCards from '../components/RosterSummaryCards'
import RosterTable from '../components/RosterTable'

function bookingLabel(booking) {
  if (!booking) return ''
  return booking.displayName || booking.name || `Booking ${booking.id?.slice(0, 8) || ''}`
}

function formatDate(value) {
  if (!value) return 'Chưa xếp lịch'
  try {
    const d = new Date(value)
    if (Number.isNaN(d.getTime())) return value
    return d.toLocaleDateString('vi-VN', { day: '2-digit', month: '2-digit', year: 'numeric' })
  } catch {
    return value
  }
}

function StudentRosterPage() {
  const [bookings, setBookings] = useState([])
  const [selectedBookingId, setSelectedBookingId] = useState('')
  const [loading, setLoading] = useState(true)
  const [students, setStudents] = useState([])
  const [studentsLoading, setStudentsLoading] = useState(false)
  const [studentFilters, setStudentFilters] = useState({
    query: '',
    className: '',
    status: 'ACTIVE',
  })
  const [importModalOpen, setImportModalOpen] = useState(false)
  const [latestResult, setLatestResult] = useState(null)

  const selectedBooking = useMemo(
    () => bookings.find((booking) => booking.id === selectedBookingId) || null,
    [bookings, selectedBookingId],
  )

  const fetchBookings = useCallback(async () => {
    try {
      const data = await listBookings()
      const sorted = [...data].sort((a, b) => new Date(b.createdAt || 0) - new Date(a.createdAt || 0))
      setBookings(sorted)
      setSelectedBookingId((current) => current || sorted[0]?.id || '')
    } catch (error) {
      toast.error(error?.message || 'Không thể tải danh sách bookings.')
    } finally {
      setLoading(false)
    }
  }, [])

  const fetchStudents = useCallback(async (bookingId, statusFilter) => {
    if (!bookingId) {
      setStudents([])
      setStudentsLoading(false)
      return
    }
    try {
      const data = await rosterApi.listStudents(bookingId, { status: statusFilter })
      setStudents(data)
    } catch (error) {
      toast.error(error?.message || 'Không thể tải danh sách học sinh.')
    } finally {
      setStudentsLoading(false)
    }
  }, [])

  useEffect(() => {
    listBookings()
      .then((data) => {
        const sorted = [...data].sort((a, b) => new Date(b.createdAt || 0) - new Date(a.createdAt || 0))
        setBookings(sorted)
        setSelectedBookingId((current) => current || sorted[0]?.id || '')
      })
      .catch((error) => toast.error(error?.message || 'Không thể tải danh sách bookings.'))
      .finally(() => setLoading(false))
  }, [])

  useEffect(() => {
    if (!selectedBookingId) {
      return
    }
    rosterApi
      .listStudents(selectedBookingId, { status: studentFilters.status })
      .then((data) => setStudents(data))
      .catch((error) => toast.error(error?.message || 'Không thể tải danh sách học sinh.'))
      .finally(() => setStudentsLoading(false))
  }, [selectedBookingId, studentFilters.status])

  const handleRefreshBookings = async () => {
    setLoading(true)
    await fetchBookings()
  }

  const handleRefreshStudents = async () => {
    if (!selectedBookingId) return
    setStudentsLoading(true)
    await fetchStudents(selectedBookingId, studentFilters.status)
  }

  const handleImported = (result) => {
    setLatestResult({
      bookingId: selectedBookingId,
      bookingName: bookingLabel(selectedBooking),
      importedAt: new Date().toISOString(),
      ...result,
    })
    setStudentsLoading(true)
    fetchStudents(selectedBookingId, studentFilters.status)
  }

  const classOptions = useMemo(
    () => [...new Set(students.map((student) => student.className).filter(Boolean))].sort((a, b) => a.localeCompare(b, 'vi')),
    [students],
  )

  const visibleStudents = useMemo(() => {
    const query = studentFilters.query.trim().toLowerCase()
    const className = studentFilters.className.trim().toLowerCase()
    return students.filter((student) => {
      const matchesQuery = !query || [
        student.fullName,
        student.fullNameMasked,
        student.parentPhone,
        student.parentPhoneMasked,
        student.gender,
        student.notes,
        student.studentCode,
      ].some((value) => String(value || '').toLowerCase().includes(query))
      const matchesClass = !className || String(student.className || '').toLowerCase() === className
      return matchesQuery && matchesClass
    })
  }, [students, studentFilters.className, studentFilters.query])

  const canImport = Boolean(selectedBookingId)

  return (
    <Stack spacing={3.5}>
      {/* Page Header */}
      <AppPageHeader
        title="Quản lý Danh sách Học sinh (Student Roster)"
        description="Nhập và theo dõi danh sách học sinh tham quan theo từng Booking chuyến đi. Dữ liệu được bảo mật theo Booking và áp dụng chính sách lưu trữ (Data Retention)."
        action={
          <Stack direction="row" spacing={1.25}>
            <Button
              variant="outlined"
              startIcon={<RefreshOutlinedIcon />}
              onClick={handleRefreshBookings}
              disabled={loading}
              sx={{ borderRadius: 2, fontWeight: 600 }}
            >
              Làm mới
            </Button>
            <Button
              variant="contained"
              startIcon={<UploadFileIcon />}
              onClick={() => setImportModalOpen(true)}
              disabled={!canImport || loading}
              sx={{
                borderRadius: 2,
                fontWeight: 700,
                px: 2.5,
                boxShadow: '0 4px 14px rgba(37, 99, 235, 0.25)',
              }}
            >
              Import danh sách Excel/CSV
            </Button>
          </Stack>
        }
      />

      {/* Booking Selector Card */}
      <Paper
        variant="outlined"
        sx={{
          borderRadius: 3,
          p: 2.5,
          border: '1px solid',
          borderColor: 'divider',
          boxShadow: '0 2px 14px rgba(0,0,0,0.02)',
        }}
      >
        <Stack spacing={2}>
          <Stack
            direction={{ xs: 'column', md: 'row' }}
            spacing={2}
            alignItems={{ md: 'center' }}
            justifyContent="space-between"
          >
            <Stack direction="row" spacing={1.5} alignItems="center" sx={{ flexGrow: 1, maxWidth: 520 }}>
              <Box
                sx={{
                  width: 40,
                  height: 40,
                  borderRadius: 2,
                  bgcolor: 'primary.50',
                  color: 'primary.main',
                  display: 'flex',
                  alignItems: 'center',
                  justifyContent: 'center',
                  flexShrink: 0,
                }}
              >
                <BookmarkBorderOutlinedIcon />
              </Box>
              <FormControl fullWidth size="small" disabled={loading || bookings.length === 0}>
                <InputLabel id="roster-booking-select-label">Chọn Booking Chuyến đi</InputLabel>
                <Select
                  labelId="roster-booking-select-label"
                  label="Chọn Booking Chuyến đi"
                  value={selectedBookingId}
                  onChange={(event) => {
                    setSelectedBookingId(event.target.value)
                    setLatestResult(null)
                    setStudentFilters({ query: '', className: '', status: 'ACTIVE' })
                  }}
                  sx={{ borderRadius: 2, fontWeight: 600 }}
                >
                  {bookings.map((booking) => (
                    <MenuItem key={booking.id} value={booking.id}>
                      {bookingLabel(booking)} ({booking.id.slice(0, 8)})
                    </MenuItem>
                  ))}
                </Select>
              </FormControl>
            </Stack>

            {selectedBooking?.status && (
              <Chip
                label={`Trạng thái: ${selectedBooking.status}`}
                size="medium"
                color="primary"
                variant="outlined"
                sx={{ fontWeight: 700, borderRadius: 2 }}
              />
            )}
          </Stack>

          {selectedBooking ? (
            <Box
              sx={{
                p: 1.5,
                borderRadius: 2,
                bgcolor: 'grey.50',
                border: '1px dashed',
                borderColor: 'divider',
              }}
            >
              <Stack direction={{ xs: 'column', sm: 'row' }} spacing={3} alignItems={{ sm: 'center' }}>
                <Stack direction="row" spacing={1} alignItems="center">
                  <GroupsOutlinedIcon color="action" fontSize="small" />
                  <Typography variant="body2" color="text.secondary">
                    Số lượng học sinh dự kiến:{' '}
                    <Typography component="span" variant="body2" fontWeight={700} color="text.primary">
                      {selectedBooking.expectedStudentCount ?? 'Chưa cập nhật'}
                    </Typography>
                  </Typography>
                </Stack>
                <Stack direction="row" spacing={1} alignItems="center">
                  <EventOutlinedIcon color="action" fontSize="small" />
                  <Typography variant="body2" color="text.secondary">
                    Ngày khởi hành dự kiến:{' '}
                    <Typography component="span" variant="body2" fontWeight={700} color="text.primary">
                      {formatDate(selectedBooking.desiredTourDate)}
                    </Typography>
                  </Typography>
                </Stack>
              </Stack>
            </Box>
          ) : !loading && bookings.length === 0 ? (
            <Alert severity="warning" sx={{ borderRadius: 2 }}>
              Tài khoản trường hiện chưa có booking nào. Vui lòng tạo đề xuất hoặc xác nhận booking trước khi nhập danh sách học sinh.
            </Alert>
          ) : null}
        </Stack>
      </Paper>

      {/* KPI Overview Cards & Latest Import Banner */}
      {selectedBooking && (
        <RosterSummaryCards
          selectedBooking={selectedBooking}
          students={students}
          classOptions={classOptions}
          latestResult={latestResult}
        />
      )}

      {/* Roster Data Table */}
      <RosterTable
        students={students}
        visibleStudents={visibleStudents}
        studentsLoading={studentsLoading}
        studentFilters={studentFilters}
        setStudentFilters={setStudentFilters}
        classOptions={classOptions}
        selectedBookingId={selectedBookingId}
        onRefresh={handleRefreshStudents}
      />

      {/* Import Excel / CSV Modal */}
      <RosterImportModal
        open={importModalOpen}
        onClose={() => setImportModalOpen(false)}
        bookingId={selectedBookingId}
        bookingLabel={bookingLabel(selectedBooking)}
        onImported={handleImported}
      />
    </Stack>
  )
}

export default StudentRosterPage
