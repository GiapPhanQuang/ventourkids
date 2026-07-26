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
  Tab,
  Tabs,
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
import { getOperationPlanByBooking } from '../../operation-plan/api/operationPlanApi'
import { useAuthStore } from '../../auth/store/authStore'
import { canInviteParents } from '../../auth/accessControl'
import { parentInvitationApi, fieldInvitationApi } from '../api/parentInvitationApi'
import { rosterApi } from '../api/rosterApi'
import AccompanyingTable from '../components/AccompanyingTable'
import RosterImportModal from '../components/RosterImportModal'
import RosterSummaryCards from '../components/RosterSummaryCards'
import RosterTable from '../components/RosterTable'
import InviteParentDialog from '../components/InviteParentDialog'
import InviteFieldAdultDialog from '../components/InviteFieldAdultDialog'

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
  const user = useAuthStore((state) => state.user)
  const canInvite = canInviteParents(user)
  const [bookings, setBookings] = useState([])
  const [selectedBookingId, setSelectedBookingId] = useState('')
  const [loading, setLoading] = useState(true)
  const [activeTab, setActiveTab] = useState('students')

  const [students, setStudents] = useState([])
  const [studentsLoading, setStudentsLoading] = useState(false)
  const [studentFilters, setStudentFilters] = useState({
    query: '',
    className: '',
    status: 'ACTIVE',
  })

  const [adults, setAdults] = useState([])
  const [adultsLoading, setAdultsLoading] = useState(false)
  const [adultFilters, setAdultFilters] = useState({
    query: '',
    role: '',
    status: 'ACTIVE',
  })

  const [importModalOpen, setImportModalOpen] = useState(false)
  const [importScope, setImportScope] = useState('STUDENTS')
  const [latestResult, setLatestResult] = useState(null)

  const [operationPlan, setOperationPlan] = useState(null)
  
  // Invitation State (Students)
  const [selectedStudentIds, setSelectedStudentIds] = useState([])
  const [studentInviteStatusMap, setStudentInviteStatusMap] = useState({})
  const [parentInviteModal, setParentInviteModal] = useState({ open: false, isResend: false })
  
  // Invitation State (Adults)
  const [selectedAdultIds, setSelectedAdultIds] = useState([])
  const [adultInviteStatusMap, setAdultInviteStatusMap] = useState({})
  const [adultInviteModal, setAdultInviteModal] = useState({ open: false, isResend: false })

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

  const fetchAdults = useCallback(async (bookingId, statusFilter) => {
    if (!bookingId) {
      setAdults([])
      setAdultsLoading(false)
      return
    }
    try {
      const data = await rosterApi.listAccompanying(bookingId, { status: statusFilter })
      setAdults(data)
    } catch (error) {
      toast.error(error?.message || 'Không thể tải danh sách GV / PH đi kèm.')
    } finally {
      setAdultsLoading(false)
    }
  }, [])

  const refreshRosterLists = useCallback(
    async (bookingId) => {
      if (!bookingId) return
      setStudentsLoading(true)
      setAdultsLoading(true)
      await Promise.all([
        fetchStudents(bookingId, studentFilters.status),
        fetchAdults(bookingId, adultFilters.status),
      ])
    },
    [adultFilters.status, fetchAdults, fetchStudents, studentFilters.status],
  )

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
    let cancelled = false

    async function loadStudents() {
      await Promise.resolve()
      if (cancelled) return

      if (!selectedBookingId) {
        setStudents([])
        setAdults([])
        setOperationPlan(null)
        setStudentInviteStatusMap({})
        setAdultInviteStatusMap({})
        return
      }

      setStudentsLoading(true)
      try {
        const [planId, studentsData] = await Promise.all([
          rosterApi.getOperationPlanId(selectedBookingId).catch(() =>
            getOperationPlanByBooking(selectedBookingId)
              .then((plan) => plan?.id || null)
              .catch(() => null),
          ),
          rosterApi.listStudents(selectedBookingId, { status: studentFilters.status }),
        ])

        if (!cancelled) {
          const plan = planId ? { id: planId } : null
          setOperationPlan(plan)
          setStudents(studentsData)

          if (plan?.id) {
            parentInvitationApi.listInvitations(plan.id)
              .then(invites => {
                if (!cancelled) {
                  const map = {}
                  invites.forEach(inv => {
                    map[inv.rosterStudentId] = inv.outcome
                  })
                  setStudentInviteStatusMap(map)
                }
              })
              .catch(err => console.warn('Failed to fetch parent invitations', err))
          } else {
            setStudentInviteStatusMap({})
          }
        }
      } catch (error) {
        if (!cancelled) toast.error(error?.message || 'Không thể tải danh sách học sinh.')
      } finally {
        if (!cancelled) setStudentsLoading(false)
      }
    }

    void loadStudents()
    return () => {
      cancelled = true
    }
  }, [selectedBookingId, studentFilters.status])

  useEffect(() => {
    let cancelled = false

    async function loadAdults() {
      await Promise.resolve()
      if (cancelled) return

      if (!selectedBookingId) {
        setAdults([])
        return
      }

      setAdultsLoading(true)
      try {
        const data = await rosterApi.listAccompanying(selectedBookingId, { status: adultFilters.status })
        if (!cancelled) {
          setAdults(data)
          if (operationPlan) {
            fieldInvitationApi.listFieldInvitations(operationPlan.id)
              .then(invites => {
                if (!cancelled) {
                  const map = {}
                  invites.forEach(inv => {
                    map[inv.accompanyingId] = inv.outcome
                  })
                  setAdultInviteStatusMap(map)
                }
              })
              .catch(err => console.warn('Failed to fetch field invitations', err))
          }
        }
      } catch (error) {
        if (!cancelled) toast.error(error?.message || 'Không thể tải danh sách GV / PH đi kèm.')
      } finally {
        if (!cancelled) setAdultsLoading(false)
      }
    }

    void loadAdults()
    return () => {
      cancelled = true
    }
  }, [selectedBookingId, adultFilters.status])

  const handleRefreshBookings = async () => {
    setLoading(true)
    await fetchBookings()
  }

  const handleRefreshStudents = async () => {
    if (!selectedBookingId) return
    setStudentsLoading(true)
    await fetchStudents(selectedBookingId, studentFilters.status)
  }

  const handleRefreshAdults = async () => {
    if (!selectedBookingId) return
    setAdultsLoading(true)
    await fetchAdults(selectedBookingId, adultFilters.status)
  }

  const handleImported = (result, scope = 'STUDENTS') => {
    setLatestResult({
      bookingId: selectedBookingId,
      bookingName: bookingLabel(selectedBooking),
      importedAt: new Date().toISOString(),
      importScope: scope,
      ...result,
    })
    setActiveTab(scope === 'ACCOMPANYING' ? 'accompanying' : 'students')
    refreshRosterLists(selectedBookingId)
  }

  const openImportModal = (scope) => {
    setImportScope(scope)
    setImportModalOpen(true)
  }

  const classOptions = useMemo(
    () => [...new Set(students.map((student) => student.className).filter(Boolean))].sort((a, b) => a.localeCompare(b, 'vi')),
    [students],
  )

  const roleOptions = useMemo(
    () => [...new Set(adults.map((adult) => adult.participantRole).filter(Boolean))].sort(),
    [adults],
  )

  const handleParentInviteSuccess = useCallback(async () => {
    if (operationPlan) {
      try {
        const invites = await parentInvitationApi.listInvitations(operationPlan.id)
        const map = {}
        invites.forEach(inv => { map[inv.rosterStudentId] = inv.outcome })
        setStudentInviteStatusMap(map)
      } catch (e) {
        console.warn('Failed to refresh parent invites after success', e)
      }
    }
  }, [operationPlan])

  const handleAdultInviteSuccess = useCallback(async () => {
    if (operationPlan) {
      try {
        const invites = await fieldInvitationApi.listFieldInvitations(operationPlan.id)
        const map = {}
        invites.forEach(inv => { map[inv.accompanyingId] = inv.outcome })
        setAdultInviteStatusMap(map)
      } catch (e) {
        console.warn('Failed to refresh field invites after success', e)
      }
    }
  }, [operationPlan])

  const visibleStudents = useMemo(() => {
    const query = studentFilters.query.trim().toLowerCase()
    const className = studentFilters.className.trim().toLowerCase()
    return students.filter((student) => {
      const matchesQuery =
        !query ||
        [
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

  const visibleAdults = useMemo(() => {
    const query = adultFilters.query.trim().toLowerCase()
    const role = adultFilters.role.trim().toUpperCase()
    return adults.filter((adult) => {
      const matchesQuery =
        !query ||
        [
          adult.fullName,
          adult.fullNameMasked,
          adult.phone,
          adult.phoneMasked,
          adult.assignedClassName,
          adult.participantRole,
        ].some((value) => String(value || '').toLowerCase().includes(query))
      const matchesRole = !role || String(adult.participantRole || '').toUpperCase() === role
      return matchesQuery && matchesRole
    })
  }, [adults, adultFilters.query, adultFilters.role])

  const canImport = Boolean(selectedBookingId)

  return (
    <Stack spacing={3.5}>
      <AppPageHeader
        title="Quản lý Roster chuyến đi"
        description="Nhập và theo dõi danh sách học sinh, giáo viên đi kèm và phụ huynh đi kèm theo từng Booking. Dữ liệu PII được mã hóa và áp dụng chính sách lưu trữ."
        action={
          <Stack direction="row" spacing={1.25} useFlexGap sx={{ flexWrap: 'wrap' }}>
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
              onClick={() => openImportModal('STUDENTS')}
              disabled={!canImport || loading}
              sx={{
                borderRadius: 2,
                fontWeight: 700,
                px: 2.5,
                boxShadow: '0 4px 14px rgba(37, 99, 235, 0.25)',
              }}
            >
              Import học sinh
            </Button>
            <Button
              variant="outlined"
              color="secondary"
              startIcon={<UploadFileIcon />}
              onClick={() => openImportModal('ACCOMPANYING')}
              disabled={!canImport || loading}
              sx={{ borderRadius: 2, fontWeight: 700, px: 2.5 }}
            >
              Import GV / PH đi kèm
            </Button>
          </Stack>
        }
      />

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
            sx={{ alignItems: { md: 'center' }, justifyContent: 'space-between' }}
          >
            <Stack direction="row" spacing={1.5} sx={{ alignItems: 'center', flexGrow: 1, maxWidth: 520 }}>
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
                    setActiveTab('students')
                    setStudentFilters({ query: '', className: '', status: 'ACTIVE' })
                    setAdultFilters({ query: '', role: '', status: 'ACTIVE' })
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
              <Stack direction={{ xs: 'column', sm: 'row' }} spacing={3} sx={{ alignItems: { sm: 'center' } }}>
                <Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}>
                  <GroupsOutlinedIcon color="action" fontSize="small" />
                  <Typography variant="body2" color="text.secondary">
                    Học sinh dự kiến:{' '}
                    <Typography component="span" variant="body2" color="text.primary" sx={{ fontWeight: 700 }}>
                      {selectedBooking.expectedStudentCount ?? 'Chưa cập nhật'}
                    </Typography>
                    {' · '}
                    Đã import:{' '}
                    <Typography component="span" variant="body2" color="text.primary" sx={{ fontWeight: 700 }}>
                      {students.filter((s) => s.rosterStatus === 'ACTIVE').length} HS
                    </Typography>
                    {' · '}
                    GV:{' '}
                    <Typography component="span" variant="body2" color="text.primary" sx={{ fontWeight: 700 }}>
                      {adults.filter((a) => a.rosterStatus === 'ACTIVE' && a.participantRole === 'TEACHER').length}
                    </Typography>
                    {' · '}
                    PH đi kèm:{' '}
                    <Typography component="span" variant="body2" color="text.primary" sx={{ fontWeight: 700 }}>
                      {
                        adults.filter(
                          (a) => a.rosterStatus === 'ACTIVE' && a.participantRole === 'ACCOMPANYING_PARENT',
                        ).length
                      }
                    </Typography>
                  </Typography>
                </Stack>
                <Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}>
                  <EventOutlinedIcon color="action" fontSize="small" />
                  <Typography variant="body2" color="text.secondary">
                    Ngày khởi hành:{' '}
                    <Typography component="span" variant="body2" color="text.primary" sx={{ fontWeight: 700 }}>
                      {formatDate(selectedBooking.desiredTourDate)}
                    </Typography>
                  </Typography>
                </Stack>
              </Stack>
            </Box>
          ) : !loading && bookings.length === 0 ? (
            <Alert severity="warning" sx={{ borderRadius: 2 }}>
              Tài khoản trường hiện chưa có booking nào. Vui lòng tạo đề xuất hoặc xác nhận booking trước khi nhập roster.
            </Alert>
          ) : null}
        </Stack>
      </Paper>

      {selectedBooking && (
        <RosterSummaryCards
          selectedBooking={selectedBooking}
          students={students}
          adults={adults}
          classOptions={classOptions}
          latestResult={latestResult}
        />
      )}

      <Box>
        <Tabs
          value={activeTab}
          onChange={(_event, value) => setActiveTab(value)}
          sx={{
            mb: 2,
            minHeight: 48,
            '& .MuiTab-root': { fontWeight: 700, minHeight: 48, textTransform: 'none' },
          }}
        >
          <Tab
            value="students"
            label={`Học sinh (${students.filter((s) => s.rosterStatus === 'ACTIVE').length})`}
          />
          <Tab
            value="accompanying"
            label={`GV / PH đi kèm (${adults.filter((a) => a.rosterStatus === 'ACTIVE').length})`}
          />
        </Tabs>

        {canInvite && selectedBookingId && !operationPlan && !studentsLoading && (
          <Alert severity="info" sx={{ mb: 2, borderRadius: 2 }}>
            Không lấy được operation plan cho booking này.
            Nếu roster đang trống, Ops có thể chưa tạo plan; nếu roster đã có học sinh mà vẫn báo vậy,
            hãy reload sau khi API cập nhật quyền.
          </Alert>
        )}

        {canInvite && operationPlan && (
          <Alert severity="success" sx={{ mb: 2, borderRadius: 2 }} variant="outlined">
            Đã gắn operation plan. Tick học sinh/người đi kèm ở bảng bên dưới rồi dùng nút{' '}
            <b>Mời phụ huynh</b> hoặc <b>Mời cài app</b> trên thanh công cụ của bảng.
          </Alert>
        )}

        {activeTab === 'students' && (
          <RosterTable
            students={students}
            visibleStudents={visibleStudents}
            studentsLoading={studentsLoading}
            studentFilters={studentFilters}
            setStudentFilters={setStudentFilters}
            classOptions={classOptions}
            selectedBookingId={selectedBookingId}
            onRefresh={handleRefreshStudents}
            operationPlanId={canInvite ? operationPlan?.id : null}
            selectedIds={selectedStudentIds}
            onSelectionChange={setSelectedStudentIds}
            inviteStatusMap={studentInviteStatusMap}
            onInvite={canInvite ? () => setParentInviteModal({ open: true, isResend: false }) : undefined}
            onResend={canInvite ? () => setParentInviteModal({ open: true, isResend: true }) : undefined}
          />
        )}

        {activeTab === 'accompanying' && (
          <AccompanyingTable
            adults={adults}
            visibleAdults={visibleAdults}
            loading={adultsLoading}
            filters={adultFilters}
            setFilters={setAdultFilters}
            roleOptions={roleOptions}
            selectedBookingId={selectedBookingId}
            onRefresh={handleRefreshAdults}
            operationPlanId={canInvite ? operationPlan?.id : null}
            selectedIds={selectedAdultIds}
            onSelectionChange={setSelectedAdultIds}
            inviteStatusMap={adultInviteStatusMap}
            onInvite={canInvite ? () => setAdultInviteModal({ open: true, isResend: false }) : undefined}
            onResend={canInvite ? () => setAdultInviteModal({ open: true, isResend: true }) : undefined}
          />
        )}
      </Box>

      <RosterImportModal
        open={importModalOpen}
        onClose={() => setImportModalOpen(false)}
        bookingId={selectedBookingId}
        scope={importScope}
        onImported={(result) => handleImported(result, importScope)}
      />

      {operationPlan && (
        <InviteParentDialog
          open={parentInviteModal.open}
          onClose={() => setParentInviteModal({ open: false, isResend: false })}
          operationPlanId={operationPlan.id}
          isResend={parentInviteModal.isResend}
          selectedStudents={students.filter((s) => selectedStudentIds.includes(s.id))}
          onSuccess={handleParentInviteSuccess}
        />
      )}

      {operationPlan && (
        <InviteFieldAdultDialog
          open={adultInviteModal.open}
          onClose={() => setAdultInviteModal({ open: false, isResend: false })}
          operationPlanId={operationPlan.id}
          isResend={adultInviteModal.isResend}
          selectedAdults={adults.filter((a) => selectedAdultIds.includes(a.id))}
          onSuccess={handleAdultInviteSuccess}
        />
      )}
    </Stack>
  )
}

export default StudentRosterPage
