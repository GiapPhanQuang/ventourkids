import {
  Avatar,
  Box,
  Button,
  Checkbox,
  Chip,
  CircularProgress,
  FormControl,
  InputAdornment,
  InputLabel,
  MenuItem,
  Paper,
  Select,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  TextField,
  Tooltip,
  Typography,
} from '@mui/material'
import SearchOutlinedIcon from '@mui/icons-material/SearchOutlined'
import PhoneOutlinedIcon from '@mui/icons-material/PhoneOutlined'
import PersonOutlinedIcon from '@mui/icons-material/PersonOutlined'
import CheckCircleIcon from '@mui/icons-material/CheckCircle'
import SendIcon from '@mui/icons-material/Send'
import ReplayIcon from '@mui/icons-material/Replay'
import VisibilityOutlinedIcon from '@mui/icons-material/VisibilityOutlined'
import EditOutlinedIcon from '@mui/icons-material/EditOutlined'
import DeleteOutlineOutlinedIcon from '@mui/icons-material/DeleteOutlineOutlined'
import PersonAddAlt1OutlinedIcon from '@mui/icons-material/PersonAddAlt1Outlined'
import IconButton from '@mui/material/IconButton'
import TablePagination from '@mui/material/TablePagination'

import AppEmptyView from '../../../shared/components/AppEmptyView'

// Invite outcome badge config
const INVITE_BADGE = {
  INVITED: { label: 'Đã mời', color: 'success' },
  RESENT: { label: 'Đã gửi lại', color: 'info' },
  LINKED_EXISTING_ACTIVE: { label: 'Đã kích hoạt', color: 'default' },
  SKIPPED_NO_PHONE: { label: 'Thiếu SĐT', color: 'warning' },
  FAILED: { label: 'Lỗi', color: 'error' },
}

// Deterministic soft color for student avatar initials
function getAvatarColor(name = '') {
  const colors = [
    { bg: '#EFF6FF', text: '#2563EB' },
    { bg: '#F0FDF4', text: '#16A34A' },
    { bg: '#FEF3C7', text: '#D97706' },
    { bg: '#F3E8FF', text: '#9333EA' },
    { bg: '#FFE4E6', text: '#E11D48' },
    { bg: '#E0F2FE', text: '#0284C7' },
  ]
  let hash = 0
  for (let i = 0; i < name.length; i += 1) {
    hash = name.charCodeAt(i) + ((hash << 5) - hash)
  }
  return colors[Math.abs(hash) % colors.length]
}

function getInitials(name = '') {
  if (!name) return 'HS'
  const parts = name.trim().split(/\s+/)
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase()
  return (parts[0][0] + parts[parts.length - 1][0]).toUpperCase()
}

export function RosterTable({
  students,
  visibleStudents,
  studentsLoading,
  studentFilters,
  setStudentFilters,
  classOptions,
  selectedBookingId,
  onRefresh,
  // Invitation props (optional — feature is hidden when operationPlanId is absent)
  operationPlanId,
  selectedIds = [],
  onSelectionChange,
  onInvite,
  onResend,
  onRecordAuthorization,
  inviteStatusMap = {}, // map[studentId -> outcome string] from invitation status query
  // Server-side pagination
  totalElements = 0,
  page = 0,
  pageSize = 50,
  onPageChange,
  onPageSizeChange,
  onViewDetail,
  canEditRoster = false,
  onAddStudent,
  onEditStudent,
  onDeleteStudent,
}) {
  const selectableStudents = visibleStudents.filter((s) => s.rosterStatus === 'ACTIVE')
  const allSelected =
    selectableStudents.length > 0 && selectableStudents.every((s) => selectedIds.includes(s.id))
  const someSelected = selectableStudents.some((s) => selectedIds.includes(s.id))

  function handleToggleAll() {
    if (!onSelectionChange) return
    if (allSelected) {
      onSelectionChange([])
    } else {
      onSelectionChange(selectableStudents.map((s) => s.id))
    }
  }

  function handleToggleOne(id) {
    if (!onSelectionChange) return
    if (selectedIds.includes(id)) {
      onSelectionChange(selectedIds.filter((x) => x !== id))
    } else {
      onSelectionChange([...selectedIds, id])
    }
  }

  const showInviteFeature = !!operationPlanId && !!onInvite
  const showAuthFeature = !!operationPlanId && !!onRecordAuthorization
  const showSelection = showInviteFeature || showAuthFeature

  return (
    <Paper
      variant="outlined"
      sx={{
        borderRadius: 3,
        overflow: 'hidden',
        border: '1px solid',
        borderColor: 'divider',
        boxShadow: '0 2px 14px rgba(0,0,0,0.02)',
      }}
    >

      {/* Table Toolbar / Filter section */}
      <Box sx={{ p: 2.5, bgcolor: 'background.paper' }}>
        <Stack spacing={2}>
          <Stack direction={{ xs: 'column', md: 'row' }} justifyContent="space-between" alignItems={{ md: 'center' }} spacing={2}>
            <Box>
              <Typography variant="h6" fontWeight={800} color="text.primary">
                Danh sách Học sinh theo Booking
              </Typography>
              <Typography variant="body2" color="text.secondary">
                Hiển thị <b>{visibleStudents.length}</b> / <b>{totalElements || students.length}</b> học sinh
                {selectedIds.length > 0 && (
                  <> · <b>{selectedIds.length}</b> đã chọn</>
                )}
              </Typography>
            </Box>
            <Stack direction="row" spacing={1} alignItems="center" flexWrap="wrap">
              {canEditRoster && onAddStudent ? (
                <Button
                  size="small"
                  variant="contained"
                  color="secondary"
                  startIcon={<PersonAddAlt1OutlinedIcon />}
                  disabled={!selectedBookingId || studentsLoading}
                  onClick={onAddStudent}
                  sx={{ fontWeight: 700, textTransform: 'none' }}
                >
                  Thêm học sinh
                </Button>
              ) : null}
              {/* Invite/Resend buttons — shown only when operationPlanId available */}
              {showInviteFeature && (
                <>
                  <Button
                    id="roster-invite-parents-btn"
                    size="small"
                    variant="contained"
                    color="primary"
                    startIcon={<SendIcon />}
                    disabled={selectedIds.length === 0 || studentsLoading}
                    onClick={() => onInvite(selectedIds)}
                    sx={{ fontWeight: 700, textTransform: 'none' }}
                  >
                    Mời phụ huynh ({selectedIds.length})
                  </Button>
                  {onResend && (
                    <Button
                      id="roster-resend-invite-btn"
                      size="small"
                      variant="outlined"
                      color="primary"
                      startIcon={<ReplayIcon />}
                      disabled={selectedIds.length === 0 || studentsLoading}
                      onClick={() => onResend(selectedIds)}
                      sx={{ fontWeight: 700, textTransform: 'none' }}
                    >
                      Gửi lại
                    </Button>
                  )}
                </>
              )}
              {showAuthFeature && (
                <Button
                  id="roster-record-auth-btn"
                  size="small"
                  variant="outlined"
                  color="secondary"
                  disabled={selectedIds.length === 0 || studentsLoading}
                  onClick={() => onRecordAuthorization(selectedIds)}
                  sx={{ fontWeight: 700, textTransform: 'none' }}
                >
                  Ghi ủy quyền ({selectedIds.length})
                </Button>
              )}
              {onRefresh && (
                <Chip
                  label="Làm mới"
                  onClick={onRefresh}
                  disabled={!selectedBookingId || studentsLoading}
                  variant="outlined"
                  color="primary"
                  sx={{ fontWeight: 600, cursor: 'pointer' }}
                />
              )}
            </Stack>
          </Stack>

          <Stack direction={{ xs: 'column', md: 'row' }} spacing={2}>
            <TextField
              label="Tìm kiếm học sinh"
              placeholder="Nhập họ tên (masked), SĐT, lớp..."
              size="small"
              fullWidth
              value={studentFilters.query}
              onChange={(e) => setStudentFilters((curr) => ({ ...curr, query: e.target.value }))}
              InputProps={{
                startAdornment: (
                  <InputAdornment position="start">
                    <SearchOutlinedIcon fontSize="small" color="action" />
                  </InputAdornment>
                ),
              }}
            />

            <FormControl size="small" sx={{ minWidth: { xs: '100%', md: 180 } }}>
              <InputLabel id="roster-class-filter-label">Lọc theo Lớp</InputLabel>
              <Select
                labelId="roster-class-filter-label"
                label="Lọc theo Lớp"
                value={studentFilters.className}
                onChange={(e) => setStudentFilters((curr) => ({ ...curr, className: e.target.value }))}
              >
                <MenuItem value="">Tất cả các lớp</MenuItem>
                {classOptions.map((className) => (
                  <MenuItem key={className} value={className}>
                    Lớp {className}
                  </MenuItem>
                ))}
              </Select>
            </FormControl>

            <FormControl size="small" sx={{ minWidth: { xs: '100%', md: 180 } }}>
              <InputLabel id="roster-status-filter-label">Trạng thái</InputLabel>
              <Select
                labelId="roster-status-filter-label"
                label="Trạng thái"
                value={studentFilters.status}
                onChange={(e) => setStudentFilters((curr) => ({ ...curr, status: e.target.value }))}
              >
                <MenuItem value="ACTIVE">ACTIVE (Đang hoạt động)</MenuItem>
                <MenuItem value="ANONYMIZED">ANONYMIZED (Đã ẩn danh)</MenuItem>
                <MenuItem value="DELETED">DELETED (Đã xóa)</MenuItem>
              </Select>
            </FormControl>
          </Stack>
        </Stack>
      </Box>

      {/* Table grid */}
      {studentsLoading ? (
        <Stack direction="row" spacing={1.5} alignItems="center" justifyContent="center" sx={{ p: 6 }}>
          <CircularProgress size={24} />
          <Typography variant="body2" color="text.secondary" fontWeight={500}>
            Đang tải dữ liệu học sinh...
          </Typography>
        </Stack>
      ) : visibleStudents.length > 0 ? (
        <>
        <TableContainer sx={{ maxHeight: 560 }}>
          <Table stickyHeader size="small">
            <TableHead>
              <TableRow>
                {showSelection && (
                  <TableCell padding="checkbox" sx={{ bgcolor: 'grey.50' }}>
                    <Checkbox
                      id="roster-table-select-all-checkbox"
                      size="small"
                      checked={allSelected}
                      indeterminate={someSelected && !allSelected}
                      onChange={handleToggleAll}
                      disabled={selectableStudents.length === 0}
                    />
                  </TableCell>
                )}
                <TableCell sx={{ fontWeight: 700, bgcolor: 'grey.50', pl: showSelection ? 0 : 3 }}>Học sinh</TableCell>
                <TableCell sx={{ fontWeight: 700, bgcolor: 'grey.50' }}>Lớp</TableCell>
                <TableCell sx={{ fontWeight: 700, bgcolor: 'grey.50' }}>Giới tính</TableCell>
                <TableCell sx={{ fontWeight: 700, bgcolor: 'grey.50' }}>SĐT Phụ huynh</TableCell>
                <TableCell sx={{ fontWeight: 700, bgcolor: 'grey.50' }}>Trạng thái</TableCell>
                {showInviteFeature && (
                  <TableCell sx={{ fontWeight: 700, bgcolor: 'grey.50' }}>Lời mời</TableCell>
                )}
                <TableCell sx={{ fontWeight: 700, bgcolor: 'grey.50', pr: 3, width: canEditRoster ? 140 : 72 }}>
                  Thao tác
                </TableCell>
              </TableRow>
            </TableHead>
            <TableBody>
              {visibleStudents.map((student) => {
                const fullName = student.fullName || student.fullNameMasked || 'N/A'
                const avatarTheme = getAvatarColor(fullName)
                const isActive = student.rosterStatus === 'ACTIVE'
                const isChecked = selectedIds.includes(student.id)
                const inviteOutcome = inviteStatusMap[student.id]
                return (
                  <TableRow
                    key={student.id}
                    hover
                    selected={isChecked}
                    sx={{
                      '&:last-child td, &:last-child th': { border: 0 },
                      transition: 'background-color 0.15s ease',
                      ...(isChecked && { bgcolor: 'primary.50' }),
                    }}
                  >
                    {showSelection && (
                      <TableCell padding="checkbox">
                        <Checkbox
                          id={`roster-row-checkbox-${student.id}`}
                          size="small"
                          checked={isChecked}
                          disabled={!isActive}
                          onChange={() => handleToggleOne(student.id)}
                        />
                      </TableCell>
                    )}
                    <TableCell sx={{ pl: showSelection ? 0 : 3, py: 1.5 }}>
                      <Stack direction="row" spacing={1.5} alignItems="center">
                        <Avatar
                          sx={{
                            width: 36,
                            height: 36,
                            bgcolor: avatarTheme.bg,
                            color: avatarTheme.text,
                            fontSize: '0.8rem',
                            fontWeight: 700,
                          }}
                        >
                          {getInitials(fullName)}
                        </Avatar>
                        <Box>
                          <Stack direction="row" alignItems="center" spacing={1}>
                            <Typography variant="body2" fontWeight={700} color="text.primary">
                              {fullName}
                            </Typography>
                            {student.rowNumber && (
                              <Chip
                                label={`#${student.rowNumber}`}
                                size="small"
                                sx={{ height: 18, fontSize: '0.65rem', fontWeight: 600, bgcolor: 'grey.100' }}
                              />
                            )}
                          </Stack>
                          <Typography variant="caption" color="text.secondary">
                            Mã HS: {student.studentCode || 'Chưa cập nhật'}
                          </Typography>
                        </Box>
                      </Stack>
                    </TableCell>

                    <TableCell>
                      {student.className ? (
                        <Chip
                          label={`Lớp ${student.className}`}
                          size="small"
                          sx={{
                            fontWeight: 600,
                            bgcolor: 'primary.50',
                            color: 'primary.main',
                            border: '1px solid',
                            borderColor: 'primary.100',
                          }}
                        />
                      ) : (
                        <Typography variant="caption" color="text.secondary">
                          —
                        </Typography>
                      )}
                    </TableCell>

                    <TableCell>
                      <Stack direction="row" spacing={0.5} alignItems="center">
                        <PersonOutlinedIcon fontSize="small" sx={{ color: 'text.secondary', fontSize: 16 }} />
                        <Typography variant="body2">{student.gender || '—'}</Typography>
                      </Stack>
                    </TableCell>

                    <TableCell>
                      {student.parentPhoneMasked || student.parentPhone ? (
                        <Stack direction="row" spacing={0.5} alignItems="center">
                          <PhoneOutlinedIcon sx={{ color: 'text.secondary', fontSize: 15 }} />
                          <Typography variant="body2" fontWeight={600} color="text.primary">
                            {student.parentPhoneMasked || student.parentPhone}
                          </Typography>
                        </Stack>
                      ) : (
                        <Typography variant="caption" color="text.secondary">
                          —
                        </Typography>
                      )}
                    </TableCell>

                    <TableCell>
                      <Chip
                        icon={student.rosterStatus === 'ACTIVE' ? <CheckCircleIcon sx={{ fontSize: '14px !important' }} /> : undefined}
                        label={student.rosterStatus}
                        size="small"
                        color={
                          student.rosterStatus === 'ACTIVE'
                            ? 'success'
                            : student.rosterStatus === 'ANONYMIZED'
                            ? 'warning'
                            : 'default'
                        }
                        sx={{ fontWeight: 700, height: 24, fontSize: '0.72rem' }}
                      />
                    </TableCell>

                    {/* Invite status column */}
                    {showInviteFeature && (
                      <TableCell>
                        {inviteOutcome && INVITE_BADGE[inviteOutcome] ? (
                          <Chip
                            label={INVITE_BADGE[inviteOutcome].label}
                            color={INVITE_BADGE[inviteOutcome].color}
                            size="small"
                            sx={{ fontWeight: 700, fontSize: '0.68rem', height: 22 }}
                          />
                        ) : (
                          <Typography variant="caption" color="text.secondary">—</Typography>
                        )}
                      </TableCell>
                    )}

                    <TableCell sx={{ pr: 2 }}>
                      <Stack direction="row" spacing={0.25} justifyContent="flex-end">
                        {onViewDetail ? (
                          <Tooltip title="Xem chi tiết">
                            <IconButton
                              size="small"
                              color="primary"
                              onClick={() => onViewDetail(student.id)}
                              aria-label="Xem chi tiết học sinh"
                            >
                              <VisibilityOutlinedIcon fontSize="small" />
                            </IconButton>
                          </Tooltip>
                        ) : null}
                        {canEditRoster && isActive && onEditStudent ? (
                          <Tooltip title="Sửa">
                            <IconButton
                              size="small"
                              onClick={() => onEditStudent(student)}
                              aria-label="Sửa học sinh"
                            >
                              <EditOutlinedIcon fontSize="small" />
                            </IconButton>
                          </Tooltip>
                        ) : null}
                        {canEditRoster && isActive && onDeleteStudent ? (
                          <Tooltip title="Xoá">
                            <IconButton
                              size="small"
                              color="error"
                              onClick={() => onDeleteStudent(student)}
                              aria-label="Xoá học sinh"
                            >
                              <DeleteOutlineOutlinedIcon fontSize="small" />
                            </IconButton>
                          </Tooltip>
                        ) : null}
                      </Stack>
                    </TableCell>
                  </TableRow>
                )
              })}
            </TableBody>
          </Table>
        </TableContainer>
        {onPageChange && (
          <TablePagination
            component="div"
            count={totalElements}
            page={page}
            onPageChange={(_e, nextPage) => onPageChange(nextPage)}
            rowsPerPage={pageSize}
            onRowsPerPageChange={(e) => onPageSizeChange?.(Number(e.target.value))}
            rowsPerPageOptions={[25, 50, 100]}
            labelRowsPerPage="Số dòng"
            labelDisplayedRows={({ from, to, count }) => `${from}–${to} / ${count !== -1 ? count : `hơn ${to}`}`}
          />
        )}
        </>
      ) : (
        <Box sx={{ p: 5 }}>
          {selectedBookingId ? (
            <AppEmptyView
              title="Không tìm thấy học sinh nào"
              description="Thử thay đổi từ khóa tìm kiếm, bộ lọc lớp hoặc bộ lọc trạng thái để xem danh sách học sinh."
            />
          ) : (
            <AppEmptyView
              title="Chưa chọn Booking"
              description="Vui lòng chọn một booking từ danh sách phía trên để tải và quản lý danh sách học sinh."
            />
          )}
        </Box>
      )}
    </Paper>
  )
}

export default RosterTable
