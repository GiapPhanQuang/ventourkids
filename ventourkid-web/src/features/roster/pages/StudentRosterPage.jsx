import { useEffect, useMemo, useState } from 'react'
import {
  Alert,
  Box,
  Button,
  Chip,
  CircularProgress,
  Divider,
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
import { toast } from 'sonner'

import AppPageHeader from '../../../shared/components/AppPageHeader'
import AppEmptyView from '../../../shared/components/AppEmptyView'
import { listBookings } from '../../booking/api/bookingApi'
import RosterImportModal from '../components/RosterImportModal'

function bookingLabel(booking) {
  if (!booking) return ''
  return booking.displayName || booking.name || `Booking ${booking.id?.slice(0, 8) || ''}`
}

function formatDate(value) {
  if (!value) return 'Not scheduled'
  return value
}

function StudentRosterPage() {
  const [bookings, setBookings] = useState([])
  const [selectedBookingId, setSelectedBookingId] = useState('')
  const [loading, setLoading] = useState(true)
  const [importModalOpen, setImportModalOpen] = useState(false)
  const [latestResult, setLatestResult] = useState(null)

  const selectedBooking = useMemo(
    () => bookings.find((booking) => booking.id === selectedBookingId) || null,
    [bookings, selectedBookingId],
  )

  const loadBookings = async () => {
    setLoading(true)
    try {
      const data = await listBookings()
      const sorted = [...data].sort((a, b) => new Date(b.createdAt || 0) - new Date(a.createdAt || 0))
      setBookings(sorted)
      setSelectedBookingId((current) => current || sorted[0]?.id || '')
    } catch (error) {
      toast.error(error?.message || 'Could not load bookings.')
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    loadBookings()
  }, [])

  const handleImported = (result) => {
    setLatestResult({
      bookingId: selectedBookingId,
      bookingName: bookingLabel(selectedBooking),
      importedAt: new Date().toISOString(),
      ...result,
    })
  }

  const canImport = Boolean(selectedBookingId)

  return (
    <Stack spacing={3}>
      <AppPageHeader
        title="Student roster import"
        description="Import danh sach hoc sinh theo tung booking. Du lieu hoc sinh duoc luu theo booking va co retention."
        action={
          <Stack direction="row" spacing={1}>
            <Button variant="outlined" startIcon={<RefreshOutlinedIcon />} onClick={loadBookings} disabled={loading}>
              Refresh
            </Button>
            <Button
              variant="contained"
              startIcon={<UploadFileIcon />}
              onClick={() => setImportModalOpen(true)}
              disabled={!canImport || loading}
            >
              Import roster
            </Button>
          </Stack>
        }
      />

      <Paper variant="outlined" sx={{ borderRadius: 2, p: 2.5 }}>
        <Stack spacing={2}>
          <Stack direction={{ xs: 'column', md: 'row' }} spacing={2} alignItems={{ md: 'center' }}>
            <FormControl fullWidth size="small" disabled={loading || bookings.length === 0}>
              <InputLabel id="roster-booking-select-label">Booking</InputLabel>
              <Select
                labelId="roster-booking-select-label"
                label="Booking"
                value={selectedBookingId}
                onChange={(event) => {
                  setSelectedBookingId(event.target.value)
                  setLatestResult(null)
                }}
              >
                {bookings.map((booking) => (
                  <MenuItem key={booking.id} value={booking.id}>
                    {bookingLabel(booking)} - {booking.id.slice(0, 8)}
                  </MenuItem>
                ))}
              </Select>
            </FormControl>
            {selectedBooking?.status && <Chip label={selectedBooking.status} size="small" color="primary" variant="outlined" />}
          </Stack>

          {loading ? (
            <Stack direction="row" spacing={1.5} alignItems="center">
              <CircularProgress size={18} />
              <Typography variant="body2" color="text.secondary">
                Loading bookings...
              </Typography>
            </Stack>
          ) : selectedBooking ? (
            <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2}>
              <Stack direction="row" spacing={1} alignItems="center">
                <GroupsOutlinedIcon color="action" fontSize="small" />
                <Typography variant="body2">
                  Expected students: <b>{selectedBooking.expectedStudentCount ?? 'N/A'}</b>
                </Typography>
              </Stack>
              <Stack direction="row" spacing={1} alignItems="center">
                <EventOutlinedIcon color="action" fontSize="small" />
                <Typography variant="body2">
                  Tour date: <b>{formatDate(selectedBooking.desiredTourDate)}</b>
                </Typography>
              </Stack>
            </Stack>
          ) : (
            <Alert severity="warning">
              No booking is available for this account. Create or confirm a booking before importing a roster.
            </Alert>
          )}
        </Stack>
      </Paper>

      {latestResult ? (
        <Paper variant="outlined" sx={{ borderRadius: 2, p: 2.5 }}>
          <Stack spacing={2}>
            <Stack direction={{ xs: 'column', sm: 'row' }} justifyContent="space-between" spacing={1}>
              <Box>
                <Typography variant="subtitle1" fontWeight={700}>
                  Latest import result
                </Typography>
                <Typography variant="body2" color="text.secondary">
                  {latestResult.bookingName} - batch {latestResult.importBatchId}
                </Typography>
              </Box>
              <Chip
                label={latestResult.status}
                color={latestResult.status === 'SUCCESS' ? 'success' : latestResult.status === 'PARTIAL_SUCCESS' ? 'warning' : 'error'}
              />
            </Stack>

            <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2}>
              <Typography variant="body2">Total rows: <b>{latestResult.totalRows ?? 0}</b></Typography>
              <Typography variant="body2">Imported: <b>{latestResult.successCount ?? 0}</b></Typography>
              <Typography variant="body2">Failed: <b>{latestResult.failedCount ?? 0}</b></Typography>
            </Stack>

            {latestResult.classSummary?.length > 0 && (
              <>
                <Divider />
                <Box>
                  <Typography variant="subtitle2" sx={{ mb: 1 }}>
                    Class summary
                  </Typography>
                  <Stack direction="row" gap={1} flexWrap="wrap">
                    {latestResult.classSummary.map((item) => (
                      <Chip
                        key={`${item.normalizedClassName}-${item.className}`}
                        label={`${item.className}: ${item.studentCount}`}
                        variant="outlined"
                      />
                    ))}
                  </Stack>
                </Box>
              </>
            )}

            {latestResult.errors?.length > 0 && (
              <Alert severity="warning">
                {latestResult.errors.length} row(s) need review. Open the import dialog again to see row-level details.
              </Alert>
            )}
          </Stack>
        </Paper>
      ) : (
        <AppEmptyView
          title="No roster imported yet"
          description="Select a booking, then import an Excel or CSV file to create booking-scoped roster rows."
        />
      )}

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
