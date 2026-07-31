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
import DownloadOutlinedIcon from '@mui/icons-material/DownloadOutlined'
import BookmarkBorderOutlinedIcon from '@mui/icons-material/BookmarkBorderOutlined'
import { toast } from 'sonner'

import AppPageHeader from '../../../shared/components/AppPageHeader'
import { listBookings } from '../../booking/api/bookingApi'
import { getOperationPlanByBooking } from '../../operation-plan/api/operationPlanApi'
import { useAuthStore } from '../../auth/store/authStore'
import {
  canInviteParents,
  canRecordAuthorizationsAsSchool,
  canRecordAuthorizationsAsStaff,
} from '../../auth/accessControl'
import { parentInvitationApi, fieldInvitationApi } from '../api/parentInvitationApi'
import { rosterApi } from '../api/rosterApi'
import AccompanyingTable from '../components/AccompanyingTable'
import RosterImportModal from '../components/RosterImportModal'
import RosterSummaryCards from '../components/RosterSummaryCards'
import RosterTable from '../components/RosterTable'
import RosterStudentDetailModal from '../components/RosterStudentDetailModal'
import RosterStudentFormDialog from '../components/RosterStudentFormDialog'
import InviteParentDialog from '../components/InviteParentDialog'
import InviteFieldAdultDialog from '../components/InviteFieldAdultDialog'
import RecordAuthorizationDialog from '../../operation-plan/components/RecordAuthorizationDialog'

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
  const canRecordAuthSchool = canRecordAuthorizationsAsSchool(user)
  const canRecordAuthStaff = canRecordAuthorizationsAsStaff(user)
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
  const [debouncedStudentQuery, setDebouncedStudentQuery] = useState('')
  const [studentPage, setStudentPage] = useState(0)
  const [studentPageSize, setStudentPageSize] = useState(50)
  const [studentTotalElements, setStudentTotalElements] = useState(0)
  const [studentTotalActive, setStudentTotalActive] = useState(0)
  const [classOptions, setClassOptions] = useState([])
  const [detailStudentId, setDetailStudentId] = useState(null)
  const [selectedStudentsById, setSelectedStudentsById] = useState({})

  const [adults, setAdults] = useState([])
  const [adultsLoading, setAdultsLoading] = useState(false)
  const [adultFilters, setAdultFilters] = useState({
    query: '',
    role: '',
    status: 'ACTIVE',
  })

  const [importModalOpen, setImportModalOpen] = useState(false)
  const [latestResult, setLatestResult] = useState(null)
  const [studentForm, setStudentForm] = useState({ open: false, mode: 'create', studentId: null })
  const [downloadingTemplate, setDownloadingTemplate] = useState(false)

  const [operationPlan, setOperationPlan] = useState(null)
  
  // Invitation State (Students)
  const [selectedStudentIds, setSelectedStudentIds] = useState([])
  const [studentInviteStatusMap, setStudentInviteStatusMap] = useState({})
  const [parentInviteModal, setParentInviteModal] = useState({ open: false, isResend: false })
  const [authDialogOpen, setAuthDialogOpen] = useState(false)
  
  // Invitation State (Adults)
  const [selectedAdultIds, setSelectedAdultIds] = useState([])
  const [adultInviteStatusMap, setAdultInviteStatusMap] = useState({})
  const [adultInviteModal, setAdultInviteModal] = useState({ open: false, isResend: false })

  const selectedBooking = useMemo(
    () => bookings.find((booking) => booking.id === selectedBookingId) || null,
    [bookings, selectedBookingId],
  )
  // School-rep auth mode is ONLINE-only (BE AUTHZ_OFFLINE_USE_PROXY).
  const canRecordAuthOnSelected =
    canRecordAuthStaff ||
    (canRecordAuthSchool && selectedBooking?.channel !== 'OFFLINE')
  const canEditRoster =
    Boolean(selectedBookingId) &&
    selectedBooking?.status === 'CONFIRMED' &&
    !operationPlan?.rosterLockedAt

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

  const fetchStudents = useCallback(async (bookingId, { status, className, query, page, size } = {}) => {
    if (!bookingId) {
      setStudents([])
      setStudentTotalElements(0)
      setStudentTotalActive(0)
      setClassOptions([])
      setStudentsLoading(false)
      return
    }
    try {
      const data = await rosterApi.listStudents(bookingId, {
        status: status || 'ACTIVE',
        className: className || undefined,
        query: query || undefined,
        page: page ?? 0,
        size: size ?? 50,
      })
      setStudents(data.content || [])
      setStudentTotalElements(data.totalElements ?? 0)
      setStudentTotalActive(data.totalActive ?? 0)
      setClassOptions(data.classNames || [])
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
        fetchStudents(bookingId, {
          status: studentFilters.status,
          className: studentFilters.className,
          query: debouncedStudentQuery,
          page: studentPage,
          size: studentPageSize,
        }),
        fetchAdults(bookingId, adultFilters.status),
      ])
    },
    [
      adultFilters.status,
      debouncedStudentQuery,
      fetchAdults,
      fetchStudents,
      studentFilters.className,
      studentFilters.status,
      studentPage,
      studentPageSize,
    ],
  )

  useEffect(() => {
    const timer = setTimeout(() => {
      setDebouncedStudentQuery(studentFilters.query.trim())
      setStudentPage(0)
    }, 350)
    return () => clearTimeout(timer)
  }, [studentFilters.query])

  useEffect(() => {
    setStudentPage(0)
  }, [studentFilters.className, studentFilters.status, selectedBookingId])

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
        setStudentTotalElements(0)
        setStudentTotalActive(0)
        setClassOptions([])
        setSelectedStudentsById({})
        setSelectedStudentIds([])
        return
      }

      setStudentsLoading(true)
      try {
        const [planRef, studentsPage] = await Promise.all([
          rosterApi.getOperationPlanRef(selectedBookingId).catch(() =>
            getOperationPlanByBooking(selectedBookingId)
              .then((plan) => (plan?.id
                ? { operationPlanId: plan.id, rosterLockedAt: plan.rosterLockedAt || null }
                : null))
              .catch(() => null),
          ),
          rosterApi.listStudents(selectedBookingId, {
            status: studentFilters.status,
            className: studentFilters.className || undefined,
            query: debouncedStudentQuery || undefined,
            page: studentPage,
            size: studentPageSize,
          }),
        ])

        if (!cancelled) {
          const plan = planRef?.operationPlanId
            ? { id: planRef.operationPlanId, rosterLockedAt: planRef.rosterLockedAt || null }
            : null
          setOperationPlan(plan)
          setStudents(studentsPage.content || [])
          setStudentTotalElements(studentsPage.totalElements ?? 0)
          setStudentTotalActive(studentsPage.totalActive ?? 0)
          setClassOptions(studentsPage.classNames || [])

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
  }, [
    selectedBookingId,
    studentFilters.status,
    studentFilters.className,
    debouncedStudentQuery,
    studentPage,
    studentPageSize,
  ])

  useEffect(() => {
    let cancelled = false

    async function loadAdults() {
      await Promise.resolve()
      if (cancelled) return

      if (!selectedBookingId) {
        setAdults([])
        setAdultInviteStatusMap({})
        return
      }

      setAdultsLoading(true)
      try {
        const data = await rosterApi.listAccompanying(selectedBookingId, { status: adultFilters.status })
        if (cancelled) return

        setAdults(data)

        // Phải đợi operationPlan (load song song với students) — nếu gọi lúc plan còn null
        // thì cột "Lời mời" trống sau reload dù DB đã có PROVISIONED/invitation.
        const planId = operationPlan?.id
        if (!planId) {
          setAdultInviteStatusMap({})
          return
        }

        try {
          const invites = await fieldInvitationApi.listFieldInvitations(planId)
          if (cancelled) return
          const map = {}
          invites.forEach((inv) => {
            map[inv.accompanyingId] = inv.outcome
          })
          setAdultInviteStatusMap(map)
        } catch (err) {
          console.warn('Failed to fetch field invitations', err)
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
  }, [selectedBookingId, adultFilters.status, operationPlan?.id])

  const handleRefreshBookings = async () => {
    setLoading(true)
    await fetchBookings()
  }

  const handleRefreshStudents = async () => {
    if (!selectedBookingId) return
    setStudentsLoading(true)
    await fetchStudents(selectedBookingId, {
      status: studentFilters.status,
      className: studentFilters.className,
      query: debouncedStudentQuery,
      page: studentPage,
      size: studentPageSize,
    })
  }

  const handleRefreshAdults = async () => {
    if (!selectedBookingId) return
    setAdultsLoading(true)
    await fetchAdults(selectedBookingId, adultFilters.status)
  }

  // 1 luồng import duy nhất (2026-07-24) — 1 file có thể cho ra cả học sinh lẫn GV/PH đi kèm cùng
  // lúc, nên không còn suy ra tab theo "scope" nữa; chỉ nạp lại cả 2 danh sách.
  const handleImported = (result) => {
    setLatestResult({
      bookingId: selectedBookingId,
      bookingName: bookingLabel(selectedBooking),
      importedAt: new Date().toISOString(),
      ...result,
    })
    refreshRosterLists(selectedBookingId)
  }

  const openImportModal = () => setImportModalOpen(true)

  const handleStudentSelectionChange = useCallback((nextIds) => {
    setSelectedStudentIds(nextIds)
    setSelectedStudentsById((prev) => {
      const next = {}
      nextIds.forEach((id) => {
        if (prev[id]) {
          next[id] = prev[id]
          return
        }
        const fromPage = students.find((s) => s.id === id)
        if (fromPage) next[id] = fromPage
      })
      return next
    })
  }, [students])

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

  const selectedStudentsForInvite = useMemo(
    () => selectedStudentIds.map((id) => selectedStudentsById[id]).filter(Boolean),
    [selectedStudentIds, selectedStudentsById],
  )

  const canImport = Boolean(selectedBookingId) && !operationPlan?.rosterLockedAt

  const handleDownloadTemplate = async () => {
    if (!selectedBookingId) return
    setDownloadingTemplate(true)
    try {
      await rosterApi.downloadTemplate(selectedBookingId)
      toast.success('Đã tải template Excel.')
    } catch (error) {
      toast.error(error?.message || 'Không tải được template.')
    } finally {
      setDownloadingTemplate(false)
    }
  }

  const handleDeleteStudent = async (student) => {
    if (!selectedBookingId || !student?.id) return
    const name = student.fullName || student.fullNameMasked || 'học sinh này'
    if (!window.confirm(`Xoá ${name} khỏi danh sách?`)) return
    try {
      await rosterApi.deleteStudent(selectedBookingId, student.id)
      toast.success('Đã xoá học sinh.')
      await refreshRosterLists(selectedBookingId)
    } catch (error) {
      toast.error(error?.message || 'Không xoá được học sinh.')
    }
  }

  return (
    <Stack spacing={3.5}>
      <AppPageHeader
        title="Quản lý Roster chuyến đi"
        description="Nhập và theo dõi danh sách học sinh, giáo viên đi kèm và phụ huynh đi kèm theo từng Booking. Sau khi import có thể thêm/sửa/xoá trực tiếp nếu chưa chốt danh sách."
        action={
          <Stack direction="row" spacing={1.25} flexWrap="wrap" useFlexGap>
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
              variant="outlined"
              startIcon={<DownloadOutlinedIcon />}
              onClick={handleDownloadTemplate}
              disabled={!selectedBookingId || downloadingTemplate || loading}
              sx={{ borderRadius: 2, fontWeight: 600 }}
            >
              {downloadingTemplate ? 'Đang tải…' : 'Tải template Excel'}
            </Button>
            <Button
              variant="contained"
              startIcon={<UploadFileIcon />}
              onClick={openImportModal}
              disabled={!canImport || loading}
              sx={{
                borderRadius: 2,
                fontWeight: 700,
                px: 2.5,
                boxShadow: '0 4px 14px rgba(37, 99, 235, 0.25)',
              }}
            >
              Import danh sách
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
                    setActiveTab('students')
                    setStudentFilters({ query: '', className: '', status: 'ACTIVE' })
                    setAdultFilters({ query: '', role: '', status: 'ACTIVE' })
                    setSelectedStudentIds([])
                    setSelectedStudentsById({})
                    setStudentPage(0)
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
                    Học sinh dự kiến:{' '}
                    <Typography component="span" variant="body2" fontWeight={700} color="text.primary">
                      {selectedBooking.expectedStudentCount ?? 'Chưa cập nhật'}
                    </Typography>
                    {' · '}
                    Đã import:{' '}
                    <Typography component="span" variant="body2" fontWeight={700} color="text.primary">
                      {studentTotalActive} HS
                    </Typography>
                    {' · '}
                    GV:{' '}
                    <Typography component="span" variant="body2" fontWeight={700} color="text.primary">
                      {adults.filter((a) => a.rosterStatus === 'ACTIVE' && a.participantRole === 'TEACHER').length}
                    </Typography>
                    {' · '}
                    PH đi kèm:{' '}
                    <Typography component="span" variant="body2" fontWeight={700} color="text.primary">
                      {
                        adults.filter(
                          (a) => a.rosterStatus === 'ACTIVE' && a.participantRole === 'ACCOMPANYING_PARENT',
                        ).length
                      }
                    </Typography>
                  </Typography>
                </Stack>
                <Stack direction="row" spacing={1} alignItems="center">
                  <EventOutlinedIcon color="action" fontSize="small" />
                  <Typography variant="body2" color="text.secondary">
                    Ngày khởi hành:{' '}
                    <Typography component="span" variant="body2" fontWeight={700} color="text.primary">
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
          activeStudentsCount={studentTotalActive}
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
            label={`Học sinh (${studentTotalActive})`}
          />
          <Tab
            value="accompanying"
            label={`GV / PH đi kèm (${adults.filter((a) => a.rosterStatus === 'ACTIVE').length})`}
          />
        </Tabs>

        {operationPlan?.rosterLockedAt ? (
          <Alert severity="warning" sx={{ mb: 2, borderRadius: 2 }}>
            Danh sách đã được chốt — không thể import / thêm / sửa / xoá học sinh. Liên hệ Ops nếu cần mở lại.
          </Alert>
        ) : null}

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
            visibleStudents={students}
            studentsLoading={studentsLoading}
            studentFilters={studentFilters}
            setStudentFilters={setStudentFilters}
            classOptions={classOptions}
            selectedBookingId={selectedBookingId}
            onRefresh={handleRefreshStudents}
            operationPlanId={canInvite || canRecordAuthOnSelected ? operationPlan?.id : null}
            selectedIds={selectedStudentIds}
            onSelectionChange={handleStudentSelectionChange}
            inviteStatusMap={studentInviteStatusMap}
            onInvite={canInvite ? () => setParentInviteModal({ open: true, isResend: false }) : undefined}
            onResend={canInvite ? () => setParentInviteModal({ open: true, isResend: true }) : undefined}
            onRecordAuthorization={canRecordAuthOnSelected ? () => setAuthDialogOpen(true) : undefined}
            totalElements={studentTotalElements}
            page={studentPage}
            pageSize={studentPageSize}
            onPageChange={setStudentPage}
            onPageSizeChange={(size) => {
              setStudentPageSize(size)
              setStudentPage(0)
            }}
            onViewDetail={setDetailStudentId}
            canEditRoster={canEditRoster}
            onAddStudent={() => setStudentForm({ open: true, mode: 'create', studentId: null })}
            onEditStudent={(student) => setStudentForm({ open: true, mode: 'edit', studentId: student.id })}
            onDeleteStudent={handleDeleteStudent}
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
        bookingLabel={bookingLabel(selectedBooking)}
        onImported={handleImported}
      />

      <RosterStudentFormDialog
        open={studentForm.open}
        mode={studentForm.mode}
        bookingId={selectedBookingId}
        studentId={studentForm.studentId}
        onClose={() => setStudentForm({ open: false, mode: 'create', studentId: null })}
        onSaved={() => refreshRosterLists(selectedBookingId)}
      />

      <RosterStudentDetailModal
        open={Boolean(detailStudentId)}
        onClose={() => setDetailStudentId(null)}
        bookingId={selectedBookingId}
        studentId={detailStudentId}
      />

      {operationPlan && (
        <InviteParentDialog
          open={parentInviteModal.open}
          onClose={() => setParentInviteModal({ open: false, isResend: false })}
          operationPlanId={operationPlan.id}
          isResend={parentInviteModal.isResend}
          selectedStudents={selectedStudentsForInvite}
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

      {operationPlan && canRecordAuthOnSelected && (
        <RecordAuthorizationDialog
          open={authDialogOpen}
          onClose={() => setAuthDialogOpen(false)}
          operationPlanId={operationPlan.id}
          students={selectedStudentsForInvite}
          booking={selectedBooking}
          mode={
            canRecordAuthSchool && selectedBooking?.channel !== 'OFFLINE' ? 'school' : 'staff'
          }
          onSuccess={() => {
            setSelectedStudentIds([])
            setAuthDialogOpen(false)
          }}
        />
      )}
    </Stack>
  )
}

export default StudentRosterPage
