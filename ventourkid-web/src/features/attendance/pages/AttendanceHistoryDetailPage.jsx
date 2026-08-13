import { useEffect, useMemo, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import {
  Alert,
  Box,
  Chip,
  Divider,
  Drawer,
  IconButton,
  InputAdornment,
  Stack,
  TextField,
  Typography,
} from '@mui/material'
import CloseOutlinedIcon from '@mui/icons-material/CloseOutlined'
import SearchOutlinedIcon from '@mui/icons-material/SearchOutlined'
import { ChevronLeft, Clock3, MapPin, UserRound, Users } from 'lucide-react'
import { toast } from 'sonner'

import EmptyState from '../../../shared/components/ui/EmptyState'
import PageHeader from '../../../shared/components/ui/PageHeader'
import StatusPill from '../../../shared/components/ui/StatusPill'
import { getTourAttendanceHistory } from '../api/attendanceApi'
import {
  activityTitle,
  attendanceMethodLabel,
  attendanceSessionStatusLabel,
  attendanceStatusLabel,
  attendanceStatusTone,
  displayStudentCode,
  formatConfidence,
  formatDate,
  formatDateTime,
  genderLabel,
  legTypeLabel,
  summaryCount,
  tourStatusLabel,
} from '../utils/attendanceLabels'

const STATUS_FILTERS = [
  { id: 'ALL', label: 'Tất cả' },
  { id: 'PRESENT', label: 'Có mặt' },
  { id: 'ABSENT', label: 'Vắng' },
  { id: 'PENDING', label: 'Chưa điểm danh' },
]

function statusChipClass(tone) {
  if (tone === 'success') return 'bg-emerald-50 text-emerald-700'
  if (tone === 'danger') return 'bg-red-50 text-red-700'
  return 'bg-amber-50 text-amber-700'
}

function AttendanceHistoryDetailPage() {
  const { tourId } = useParams()
  const navigate = useNavigate()
  const [history, setHistory] = useState(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [selectedPlanItemId, setSelectedPlanItemId] = useState('')
  const [statusFilter, setStatusFilter] = useState('ALL')
  const [query, setQuery] = useState('')
  const [selectedStudent, setSelectedStudent] = useState(null)

  const loadHistory = () => {
    setLoading(true)
    setError('')
    setSelectedStudent(null)
    getTourAttendanceHistory(tourId)
      .then((data) => {
        setHistory(data)
        const firstId = data?.activities?.[0]?.planItemId || ''
        setSelectedPlanItemId(firstId)
      })
      .catch((err) => {
        setHistory(null)
        setError(err?.message || 'Không tải được lịch sử điểm danh.')
        toast.error(err?.message || 'Không tải được lịch sử điểm danh.')
      })
      .finally(() => setLoading(false))
  }

  useEffect(() => {
    loadHistory()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [tourId])

  const activities = history?.activities || []
  const selectedActivity = activities.find((item) => String(item.planItemId) === String(selectedPlanItemId))
    || activities[0]
    || null

  const filteredStudents = useMemo(() => {
    const students = selectedActivity?.students || []
    const keyword = query.trim().toLowerCase()
    return students.filter((student) => {
      const status = String(student.status || 'PENDING').toUpperCase()
      const normalizedStatus = status === 'LATE' ? 'ABSENT' : status
      if (statusFilter !== 'ALL' && normalizedStatus !== statusFilter) return false
      if (!keyword) return true
      return [student.fullName, student.className, student.studentCode, student.vehicleLabel]
        .filter(Boolean)
        .some((value) => String(value).toLowerCase().includes(keyword))
    })
  }, [query, selectedActivity, statusFilter])

  const summary = selectedActivity?.summary || {}

  return (
    <>
      <PageHeader
        crumbs={[
          { label: 'Lịch sử điểm danh', to: '/attendance/history' },
          { label: history?.tourName || 'Chi tiết tour' },
        ]}
        eyebrow="Điểm danh"
        title={history?.tourName || 'Lịch sử điểm danh theo hoạt động'}
        description={history
          ? `${history.schoolName || 'Chưa rõ trường'} · ${formatDate(history.tourDate)} · ${history.rosterCount || 0} học sinh`
          : 'Xem sĩ số, trạng thái và chi tiết người điểm danh theo từng hoạt động.'}
        onRefresh={loadHistory}
        refreshing={loading}
        actions={history ? <StatusPill status={history.status} label={tourStatusLabel(history.status)} /> : null}
      />

      <button
        type="button"
        onClick={() => navigate('/attendance/history')}
        className="mb-4 inline-flex cursor-pointer items-center gap-1 text-sm font-medium text-slate-500 transition-colors duration-200 hover:text-slate-800"
      >
        <ChevronLeft size={16} />
        Quay lại danh sách tour
      </button>

      {loading && !history ? (
        <div className="rounded-xl border border-slate-200 bg-white px-5 py-10 text-sm text-slate-500">
          Đang tải lịch sử điểm danh…
        </div>
      ) : error && !history ? (
        <Alert severity="error">{error}</Alert>
      ) : activities.length === 0 ? (
        <EmptyState
          icon={Users}
          title="Tour chưa có hoạt động điểm danh"
          description="Khi giáo viên hoặc hướng dẫn viên mở phiên điểm danh, kết quả sẽ hiện theo từng hoạt động."
        />
      ) : (
        <div className="grid gap-4 lg:grid-cols-[280px_minmax(0,1fr)]">
          <aside className="rounded-xl border border-slate-200 bg-white p-3">
            <p className="px-2 pb-2 text-xs font-semibold uppercase tracking-wide text-slate-400">
              Hoạt động
            </p>
            <div className="grid gap-1">
              {activities.map((activity) => {
                const selected = String(activity.planItemId) === String(selectedActivity?.planItemId)
                const present = summaryCount(activity.summary, 'present')
                const total = summaryCount(activity.summary, 'total')
                const leg = legTypeLabel(activity.legType)
                return (
                  <button
                    key={activity.planItemId}
                    type="button"
                    onClick={() => {
                      setSelectedPlanItemId(activity.planItemId)
                      setSelectedStudent(null)
                    }}
                    className={`cursor-pointer rounded-lg px-3 py-2.5 text-left transition-colors duration-200 ${
                      selected ? 'bg-slate-900 text-white' : 'text-slate-700 hover:bg-slate-50'
                    }`}
                  >
                    <p className={`text-sm font-semibold ${selected ? 'text-white' : 'text-slate-900'}`}>
                      {activityTitle(activity)}
                    </p>
                    <p className={`mt-1 text-xs ${selected ? 'text-slate-300' : 'text-slate-500'}`}>
                      {[leg, activity.destinationName, activity.vehicleLabel].filter(Boolean).join(' · ') || 'Điểm danh'}
                    </p>
                    <p className={`mt-1 text-xs font-medium ${selected ? 'text-sky-200' : 'text-slate-500'}`}>
                      {present}/{total} có mặt
                    </p>
                  </button>
                )
              })}
            </div>
          </aside>

          <section className="min-w-0">
            <div className="mb-4 rounded-xl border border-slate-200 bg-white p-5">
              <div className="flex flex-col gap-3 sm:flex-row sm:items-start sm:justify-between">
                <div>
                  <h2 className="text-lg font-semibold text-slate-900">{activityTitle(selectedActivity)}</h2>
                  <div className="mt-2 flex flex-wrap gap-x-4 gap-y-1 text-sm text-slate-500">
                    {selectedActivity?.destinationName ? (
                      <span className="inline-flex items-center gap-1.5">
                        <MapPin size={14} />
                        {selectedActivity.destinationName}
                      </span>
                    ) : null}
                    {selectedActivity?.plannedStart ? (
                      <span className="inline-flex items-center gap-1.5">
                        <Clock3 size={14} />
                        {formatDateTime(selectedActivity.plannedStart)}
                      </span>
                    ) : null}
                    {selectedActivity?.vehicleLabel ? <span>{selectedActivity.vehicleLabel}</span> : null}
                    {legTypeLabel(selectedActivity?.legType) ? <span>{legTypeLabel(selectedActivity.legType)}</span> : null}
                  </div>
                </div>
              </div>

              <div className="mt-4 flex flex-wrap gap-2">
                <Chip label={`Sĩ số ${summaryCount(summary, 'total')}`} size="small" />
                <Chip color="success" label={`Có mặt ${summaryCount(summary, 'present')}`} size="small" />
                <Chip color="error" label={`Vắng ${summaryCount(summary, 'absent')}`} size="small" />
                <Chip label={`Chưa điểm danh ${summaryCount(summary, 'pending')}`} size="small" />
              </div>

              {(selectedActivity?.sessions || []).length > 0 ? (
                <p className="mt-3 text-xs text-slate-500">
                  {(selectedActivity.sessions || []).length} phiên · phiên gần nhất{' '}
                  {attendanceSessionStatusLabel(selectedActivity.sessions[0]?.status).toLowerCase()}
                  {selectedActivity.sessions[0]?.startedByName ? ` · ${selectedActivity.sessions[0].startedByName}` : ''}
                </p>
              ) : (
                <p className="mt-3 text-xs text-amber-700">Hoạt động này chưa có phiên điểm danh.</p>
              )}
            </div>

            <div className="rounded-xl border border-slate-200 bg-white">
              <div className="flex flex-col gap-3 border-b border-slate-100 p-4 sm:flex-row sm:items-center sm:justify-between">
                <div className="flex flex-wrap gap-2">
                  {STATUS_FILTERS.map((item) => (
                    <button
                      key={item.id}
                      type="button"
                      onClick={() => setStatusFilter(item.id)}
                      className={`cursor-pointer rounded-full px-3 py-1.5 text-xs font-medium transition-colors duration-200 ${
                        statusFilter === item.id
                          ? 'bg-slate-900 text-white'
                          : 'border border-slate-200 text-slate-600 hover:bg-slate-50'
                      }`}
                    >
                      {item.label}
                    </button>
                  ))}
                </div>
                <TextField
                  size="small"
                  placeholder="Tìm học sinh, lớp, xe…"
                  value={query}
                  onChange={(event) => setQuery(event.target.value)}
                  InputProps={{
                    startAdornment: (
                      <InputAdornment position="start">
                        <SearchOutlinedIcon fontSize="small" />
                      </InputAdornment>
                    ),
                  }}
                  sx={{ minWidth: { sm: 240 } }}
                />
              </div>

              {filteredStudents.length === 0 ? (
                <div className="px-5 py-10 text-center text-sm text-slate-500">
                  Không có học sinh khớp bộ lọc.
                </div>
              ) : (
                <div className="divide-y divide-slate-100">
                  {filteredStudents.map((student) => {
                    const tone = attendanceStatusTone(student.status)
                    return (
                      <button
                        key={student.rosterStudentId}
                        type="button"
                        onClick={() => setSelectedStudent(student)}
                        className="flex w-full cursor-pointer items-center justify-between gap-3 px-5 py-3.5 text-left transition-colors duration-200 hover:bg-sky-50/50"
                      >
                        <div className="min-w-0">
                          <p className="truncate font-semibold text-slate-900">{student.fullName || 'Học sinh'}</p>
                          <p className="mt-0.5 truncate text-xs text-slate-500">
                            {[student.className ? `Lớp ${student.className}` : null, student.vehicleLabel]
                              .filter(Boolean)
                              .join(' · ') || 'Chưa có thông tin lớp/xe'}
                          </p>
                        </div>
                        <span className={`shrink-0 rounded-full px-2.5 py-1 text-xs font-medium ${statusChipClass(tone)}`}>
                          {attendanceStatusLabel(student.status)}
                        </span>
                      </button>
                    )
                  })}
                </div>
              )}
            </div>
          </section>
        </div>
      )}

      <Drawer
        anchor="right"
        open={Boolean(selectedStudent)}
        onClose={() => setSelectedStudent(null)}
        PaperProps={{ sx: { width: { xs: '100%', sm: 420 } } }}
      >
        {selectedStudent ? (
          <Box sx={{ display: 'flex', flexDirection: 'column', height: '100%' }}>
            <Stack direction="row" sx={{ alignItems: 'center', justifyContent: 'space-between', px: 2.5, py: 2 }}>
              <Typography sx={{ fontWeight: 800 }}>Chi tiết điểm danh</Typography>
              <IconButton aria-label="Đóng" onClick={() => setSelectedStudent(null)}>
                <CloseOutlinedIcon />
              </IconButton>
            </Stack>
            <Divider />
            <Box sx={{ flex: 1, overflowY: 'auto', px: 2.5, py: 2.5 }}>
              <Stack spacing={2.5}>
                <Stack direction="row" spacing={1.5} sx={{ alignItems: 'center' }}>
                  <span className="flex size-11 items-center justify-center rounded-full bg-slate-100 text-slate-500">
                    <UserRound size={20} />
                  </span>
                  <div>
                    <p className="text-base font-semibold text-slate-900">{selectedStudent.fullName}</p>
                    <p className="text-sm text-slate-500">{selectedStudent.className ? `Lớp ${selectedStudent.className}` : 'Chưa rõ lớp'}</p>
                  </div>
                </Stack>

                <span className={`w-fit rounded-full px-2.5 py-1 text-xs font-medium ${statusChipClass(attendanceStatusTone(selectedStudent.status))}`}>
                  {attendanceStatusLabel(selectedStudent.status)}
                </span>

                <div className="grid gap-3 rounded-xl border border-slate-200 bg-slate-50 p-4">
                  <DetailRow label="Thời gian điểm danh" value={formatDateTime(selectedStudent.recordedAt)} />
                  <DetailRow label="Người điểm danh" value={selectedStudent.markedByName || '—'} />
                  <DetailRow label="Phương thức" value={attendanceMethodLabel(selectedStudent.method)} />
                  <DetailRow label="Độ tin cậy" value={formatConfidence(selectedStudent.confidence)} />
                  <DetailRow label="Phiên điểm danh" value={selectedStudent.sessionName || '—'} />
                  {selectedStudent.overrideReason ? (
                    <DetailRow label="Lý do ghi đè" value={selectedStudent.overrideReason} />
                  ) : null}
                </div>

                <div>
                  <p className="mb-2 text-xs font-semibold uppercase tracking-wide text-slate-400">Thông tin học sinh</p>
                  <div className="grid gap-3 rounded-xl border border-slate-200 p-4">
                    <DetailRow label="Mã học sinh" value={displayStudentCode(selectedStudent.studentCode)} />
                    <DetailRow label="Giới tính" value={genderLabel(selectedStudent.gender)} />
                    <DetailRow label="Lớp" value={selectedStudent.className || '—'} />
                    <DetailRow label="Xe" value={selectedStudent.vehicleLabel || '—'} />
                    <DetailRow label="Hoạt động" value={activityTitle(selectedActivity)} />
                    <DetailRow label="Điểm đến" value={selectedActivity?.destinationName || '—'} />
                    <DetailRow label="Mốc điểm danh" value={selectedActivity?.checkpointName || '—'} />
                  </div>
                </div>
              </Stack>
            </Box>
          </Box>
        ) : null}
      </Drawer>
    </>
  )
}

function DetailRow({ label, value }) {
  return (
    <div>
      <p className="text-xs font-medium text-slate-400">{label}</p>
      <p className="mt-0.5 text-sm font-medium text-slate-800">{value || '—'}</p>
    </div>
  )
}

export default AttendanceHistoryDetailPage
