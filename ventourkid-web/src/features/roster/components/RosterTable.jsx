import {
  Avatar,
  Box,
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

import AppEmptyView from '../../../shared/components/AppEmptyView'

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
}) {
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
                Hiển thị <b>{visibleStudents.length}</b> / <b>{students.length}</b> học sinh
              </Typography>
            </Box>
            {onRefresh && (
              <Box>
                <Chip
                  label="Làm mới danh sách"
                  onClick={onRefresh}
                  disabled={!selectedBookingId || studentsLoading}
                  variant="outlined"
                  color="primary"
                  sx={{ fontWeight: 600, cursor: 'pointer' }}
                />
              </Box>
            )}
          </Stack>

          <Stack direction={{ xs: 'column', md: 'row' }} spacing={2}>
            <TextField
              label="Tìm kiếm học sinh"
              placeholder="Nhập họ tên, SĐT phụ huynh, ghi chú..."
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
        <TableContainer sx={{ maxHeight: 560 }}>
          <Table stickyHeader size="small">
            <TableHead>
              <TableRow>
                <TableCell sx={{ fontWeight: 700, bgcolor: 'grey.50', pl: 3 }}>Học sinh</TableCell>
                <TableCell sx={{ fontWeight: 700, bgcolor: 'grey.50' }}>Lớp</TableCell>
                <TableCell sx={{ fontWeight: 700, bgcolor: 'grey.50' }}>Ngày sinh</TableCell>
                <TableCell sx={{ fontWeight: 700, bgcolor: 'grey.50' }}>Giới tính</TableCell>
                <TableCell sx={{ fontWeight: 700, bgcolor: 'grey.50' }}>Phụ huynh</TableCell>
                <TableCell sx={{ fontWeight: 700, bgcolor: 'grey.50' }}>SĐT Phụ huynh</TableCell>
                <TableCell sx={{ fontWeight: 700, bgcolor: 'grey.50' }}>Trạng thái</TableCell>
                <TableCell sx={{ fontWeight: 700, bgcolor: 'grey.50', pr: 3 }}>Ghi chú</TableCell>
              </TableRow>
            </TableHead>
            <TableBody>
              {visibleStudents.map((student) => {
                const fullName = student.fullName || student.fullNameMasked || 'N/A'
                const avatarTheme = getAvatarColor(fullName)
                return (
                  <TableRow
                    key={student.id}
                    hover
                    sx={{
                      '&:last-child td, &:last-child th': { border: 0 },
                      transition: 'background-color 0.15s ease',
                    }}
                  >
                    <TableCell sx={{ pl: 3, py: 1.5 }}>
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
                      <Typography variant="body2" color="text.secondary">
                        {student.dateOfBirth || '—'}
                      </Typography>
                    </TableCell>

                    <TableCell>
                      <Stack direction="row" spacing={0.5} alignItems="center">
                        <PersonOutlinedIcon fontSize="small" sx={{ color: 'text.secondary', fontSize: 16 }} />
                        <Typography variant="body2">{student.gender || '—'}</Typography>
                      </Stack>
                    </TableCell>

                    <TableCell>
                      <Typography variant="body2" fontWeight={500}>
                        {student.parentName || '—'}
                      </Typography>
                    </TableCell>

                    <TableCell>
                      {student.parentPhone || student.parentPhoneMasked ? (
                        <Stack direction="row" spacing={0.5} alignItems="center">
                          <PhoneOutlinedIcon sx={{ color: 'text.secondary', fontSize: 15 }} />
                          <Typography variant="body2" fontWeight={600} color="text.primary">
                            {student.parentPhone || student.parentPhoneMasked}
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

                    <TableCell sx={{ maxWidth: 220, pr: 3 }}>
                      {student.notes ? (
                        <Tooltip title={student.notes}>
                          <Typography variant="body2" color="text.secondary" noWrap>
                            {student.notes}
                          </Typography>
                        </Tooltip>
                      ) : (
                        <Typography variant="caption" color="text.secondary">
                          —
                        </Typography>
                      )}
                    </TableCell>
                  </TableRow>
                )
              })}
            </TableBody>
          </Table>
        </TableContainer>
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
