import { useState } from 'react'
import {
  Box,
  Card,
  Chip,
  Collapse,
  Divider,
  IconButton,
  LinearProgress,
  List,
  ListItem,
  ListItemText,
  Stack,
  Tooltip,
  Typography,
} from '@mui/material'
import CheckCircleOutlinedIcon from '@mui/icons-material/CheckCircleOutlined'
import ExpandLessIcon from '@mui/icons-material/ExpandLess'
import ExpandMoreIcon from '@mui/icons-material/ExpandMore'
import GroupsOutlinedIcon from '@mui/icons-material/GroupsOutlined'
import SchoolOutlinedIcon from '@mui/icons-material/SchoolOutlined'
import EventOutlinedIcon from '@mui/icons-material/EventOutlined'
import FamilyRestroomOutlinedIcon from '@mui/icons-material/FamilyRestroomOutlined'
import ErrorOutlinedIcon from '@mui/icons-material/ErrorOutlined'
import WarningAmberOutlinedIcon from '@mui/icons-material/WarningAmberOutlined'

import { bookingStatusLabel } from '../../booking/constants'
import { accompanyingRoleLabel } from '../constants'

const IMPORT_STATUS_LABELS = {
  SUCCESS: 'Thành công',
  PARTIAL_SUCCESS: 'Thành công một phần',
  FAILED: 'Thất bại',
  REJECTED: 'Bị từ chối',
}

function importStatusLabel(status) {
  return IMPORT_STATUS_LABELS[status] || 'Chưa xác định'
}

function formatDate(dateStr) {
  if (!dateStr) return 'Chưa xác định'
  try {
    const date = new Date(dateStr)
    if (Number.isNaN(date.getTime())) return dateStr
    return date.toLocaleDateString('vi-VN', {
      day: '2-digit',
      month: '2-digit',
      year: 'numeric',
    })
  } catch {
    return dateStr
  }
}

function isRosterVisible(status) {
  return status === 'ACTIVE' || status === 'ANONYMIZED'
}

function countActiveByRole(adults, role) {
  return adults.filter((a) => isRosterVisible(a.rosterStatus) && a.participantRole === role).length
}

export function RosterSummaryCards({ selectedBooking, students, adults = [], classOptions, latestResult, activeStudentsCount }) {
  const [showErrors, setShowErrors] = useState(false)

  const activeStudentsCountResolved =
    typeof activeStudentsCount === 'number'
      ? activeStudentsCount
      : students.filter((s) => isRosterVisible(s.rosterStatus)).length
  const activeTeacherCount = countActiveByRole(adults, 'TEACHER')
  const activeParentCount = countActiveByRole(adults, 'ACCOMPANYING_PARENT')
  const expectedCount = selectedBooking?.expectedStudentCount
  const expectedTeacherCount = selectedBooking?.expectedTeacherCount
  const expectedParentCount = selectedBooking?.expectedParentCount

  const completionRate =
    expectedCount && expectedCount > 0
      ? Math.min(Math.round((activeStudentsCountResolved / expectedCount) * 100), 100)
      : null

  const topClassesText =
    classOptions.length > 0
      ? classOptions.slice(0, 4).join(', ') + (classOptions.length > 4 ? ` (+${classOptions.length - 4})` : '')
      : 'Chưa có dữ liệu lớp'

  return (
    <Stack spacing={2.5}>
      {/* KPI Summary Cards */}
      <Box
        sx={{
          display: 'grid',
          gap: 2,
          gridTemplateColumns: {
            xs: '1fr',
            sm: 'repeat(2, minmax(0, 1fr))',
            lg: 'repeat(5, minmax(0, 1fr))',
          },
        }}
      >
        <Card
            variant="outlined"
            sx={{
              p: 2.25,
              borderRadius: 3,
              height: '100%',
              display: 'flex',
              flexDirection: 'column',
              justifyContent: 'space-between',
              boxShadow: '0 2px 12px rgba(0,0,0,0.03)',
              border: '1px solid',
              borderColor: 'divider',
              transition: 'all 0.2s ease-in-out',
              '&:hover': {
                borderColor: 'primary.main',
                boxShadow: '0 4px 18px rgba(37, 99, 235, 0.08)',
              },
            }}
          >
            <Stack spacing={1.5}>
              <Stack direction="row" justifyContent="space-between" alignItems="center">
                <Typography variant="caption" fontWeight={600} color="text.secondary" sx={{ textTransform: 'uppercase', letterSpacing: 0.5 }}>
                  Sĩ số học sinh
                </Typography>
                <Box
                  sx={{
                    width: 38,
                    height: 38,
                    borderRadius: 2,
                    bgcolor: 'primary.50',
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'center',
                    color: 'primary.main',
                  }}
                >
                  <GroupsOutlinedIcon fontSize="small" />
                </Box>
              </Stack>
              <Box>
                <Stack direction="row" alignItems="baseline" spacing={1}>
                  <Typography variant="h5" fontWeight={800} color="text.primary">
                    {activeStudentsCountResolved}
                  </Typography>
                  <Typography variant="body2" color="text.secondary" fontWeight={500}>
                    / {expectedCount ?? '—'} dự kiến
                  </Typography>
                </Stack>
                {completionRate !== null ? (
                  <Stack spacing={0.75} sx={{ mt: 1.25 }}>
                    <Stack direction="row" justifyContent="space-between" alignItems="center">
                      <Typography variant="caption" color="text.secondary">
                        Tiến độ hoàn thiện
                      </Typography>
                      <Typography variant="caption" fontWeight={700} color="primary.main">
                        {completionRate}%
                      </Typography>
                    </Stack>
                    <LinearProgress
                      variant="determinate"
                      value={completionRate}
                      sx={{
                        height: 6,
                        borderRadius: 3,
                        bgcolor: 'primary.50',
                        '& .MuiLinearProgress-bar': {
                          borderRadius: 3,
                        },
                      }}
                    />
                  </Stack>
                ) : (
                  <Typography variant="caption" color="text.secondary" display="block" sx={{ mt: 0.5 }}>
                    Cập nhật danh sách theo booking
                  </Typography>
                )}
              </Box>
            </Stack>
          </Card>

        <Card
            variant="outlined"
            sx={{
              p: 2.25,
              borderRadius: 3,
              height: '100%',
              display: 'flex',
              flexDirection: 'column',
              justifyContent: 'space-between',
              boxShadow: '0 2px 12px rgba(0,0,0,0.03)',
              border: '1px solid',
              borderColor: 'divider',
              transition: 'all 0.2s ease-in-out',
              '&:hover': {
                borderColor: 'info.main',
                boxShadow: '0 4px 18px rgba(14, 165, 233, 0.08)',
              },
            }}
          >
            <Stack spacing={1.5}>
              <Stack direction="row" justifyContent="space-between" alignItems="center">
                <Typography variant="caption" fontWeight={600} color="text.secondary" sx={{ textTransform: 'uppercase', letterSpacing: 0.5 }}>
                  Quy mô lớp học
                </Typography>
                <Box
                  sx={{
                    width: 38,
                    height: 38,
                    borderRadius: 2,
                    bgcolor: 'info.50',
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'center',
                    color: 'info.main',
                  }}
                >
                  <SchoolOutlinedIcon fontSize="small" />
                </Box>
              </Stack>
              <Box>
                <Typography variant="h5" fontWeight={800} color="text.primary">
                  {classOptions.length} <Typography component="span" variant="body1" color="text.secondary" fontWeight={600}>lớp</Typography>
                </Typography>
                <Tooltip title={topClassesText}>
                  <Typography
                    variant="caption"
                    color="text.secondary"
                    noWrap
                    display="block"
                    sx={{ mt: 1 }}
                  >
                    {topClassesText}
                  </Typography>
                </Tooltip>
              </Box>
            </Stack>
          </Card>

        <Card
            variant="outlined"
            sx={{
              p: 2.25,
              borderRadius: 3,
              height: '100%',
              display: 'flex',
              flexDirection: 'column',
              justifyContent: 'space-between',
              boxShadow: '0 2px 12px rgba(0,0,0,0.03)',
              border: '1px solid',
              borderColor: 'divider',
              transition: 'all 0.2s ease-in-out',
              '&:hover': {
                borderColor: 'success.main',
                boxShadow: '0 4px 18px rgba(16, 185, 129, 0.08)',
              },
            }}
          >
            <Stack spacing={1.5}>
              <Stack direction="row" justifyContent="space-between" alignItems="center">
                <Typography variant="caption" fontWeight={600} color="text.secondary" sx={{ textTransform: 'uppercase', letterSpacing: 0.5 }}>
                  Giáo viên đi kèm
                </Typography>
                <Box
                  sx={{
                    width: 38,
                    height: 38,
                    borderRadius: 2,
                    bgcolor: 'success.50',
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'center',
                    color: 'success.main',
                  }}
                >
                  <SchoolOutlinedIcon fontSize="small" />
                </Box>
              </Stack>
              <Box>
                <Stack direction="row" alignItems="baseline" spacing={1}>
                  <Typography variant="h5" fontWeight={800} color="text.primary">
                    {activeTeacherCount}
                  </Typography>
                  <Typography variant="body2" color="text.secondary" fontWeight={500}>
                    / {expectedTeacherCount ?? '—'} dự kiến
                  </Typography>
                </Stack>
                <Typography variant="caption" color="text.secondary" display="block" sx={{ mt: 1 }}>
                  {activeTeacherCount === 0 ? 'Chưa import giáo viên đi kèm' : 'Đã có trong danh sách đi kèm'}
                </Typography>
              </Box>
            </Stack>
          </Card>

        <Card
            variant="outlined"
            sx={{
              p: 2.25,
              borderRadius: 3,
              height: '100%',
              display: 'flex',
              flexDirection: 'column',
              justifyContent: 'space-between',
              boxShadow: '0 2px 12px rgba(0,0,0,0.03)',
              border: '1px solid',
              borderColor: 'divider',
              transition: 'all 0.2s ease-in-out',
              '&:hover': {
                borderColor: 'secondary.main',
                boxShadow: '0 4px 18px rgba(124, 58, 237, 0.08)',
              },
            }}
          >
            <Stack spacing={1.5}>
              <Stack direction="row" justifyContent="space-between" alignItems="center">
                <Typography variant="caption" fontWeight={600} color="text.secondary" sx={{ textTransform: 'uppercase', letterSpacing: 0.5 }}>
                  Phụ huynh đi kèm
                </Typography>
                <Box
                  sx={{
                    width: 38,
                    height: 38,
                    borderRadius: 2,
                    bgcolor: 'secondary.50',
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'center',
                    color: 'secondary.main',
                  }}
                >
                  <FamilyRestroomOutlinedIcon fontSize="small" />
                </Box>
              </Stack>
              <Box>
                <Stack direction="row" alignItems="baseline" spacing={1}>
                  <Typography variant="h5" fontWeight={800} color="text.primary">
                    {activeParentCount}
                  </Typography>
                  <Typography variant="body2" color="text.secondary" fontWeight={500}>
                    / {expectedParentCount ?? '—'} dự kiến
                  </Typography>
                </Stack>
                <Typography variant="caption" color="text.secondary" display="block" sx={{ mt: 1 }}>
                  {activeParentCount === 0 ? 'Chưa import phụ huynh đi kèm' : 'Đã có trong danh sách đi kèm'}
                </Typography>
              </Box>
            </Stack>
          </Card>

        <Card
            variant="outlined"
            sx={{
              p: 2.25,
              borderRadius: 3,
              height: '100%',
              display: 'flex',
              flexDirection: 'column',
              justifyContent: 'space-between',
              boxShadow: '0 2px 12px rgba(0,0,0,0.03)',
              border: '1px solid',
              borderColor: 'divider',
              transition: 'all 0.2s ease-in-out',
              '&:hover': {
                borderColor: 'warning.main',
                boxShadow: '0 4px 18px rgba(245, 158, 11, 0.08)',
              },
            }}
          >
            <Stack spacing={1.5}>
              <Stack direction="row" justifyContent="space-between" alignItems="center">
                <Typography variant="caption" fontWeight={600} color="text.secondary" sx={{ textTransform: 'uppercase', letterSpacing: 0.5 }}>
                  Khởi hành tour
                </Typography>
                <Box
                  sx={{
                    width: 38,
                    height: 38,
                    borderRadius: 2,
                    bgcolor: 'warning.50',
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'center',
                    color: 'warning.main',
                  }}
                >
                  <EventOutlinedIcon fontSize="small" />
                </Box>
              </Stack>
              <Box>
                <Typography variant="h6" fontWeight={800} color="text.primary">
                  {formatDate(selectedBooking?.desiredTourDate)}
                </Typography>
                <Box sx={{ mt: 1 }}>
                  {selectedBooking?.status ? (
                    <Chip
                      label={bookingStatusLabel(selectedBooking.status)}
                      size="small"
                      color="primary"
                      sx={{ height: 22, fontSize: '0.7rem', fontWeight: 700 }}
                    />
                  ) : (
                    <Typography variant="caption" color="text.secondary">
                      Chưa chọn booking
                    </Typography>
                  )}
                </Box>
              </Box>
            </Stack>
          </Card>
      </Box>

      {/* Latest Import Banner */}
      {latestResult && (
        <Card
          variant="outlined"
          sx={{
            borderRadius: 3,
            p: 2.5,
            border: '1px solid',
            borderColor:
              latestResult.status === 'SUCCESS'
                ? 'success.light'
                : latestResult.status === 'PARTIAL_SUCCESS'
                ? 'warning.light'
                : 'error.light',
            bgcolor:
              latestResult.status === 'SUCCESS'
                ? 'rgba(16, 185, 129, 0.04)'
                : latestResult.status === 'PARTIAL_SUCCESS'
                ? 'rgba(245, 158, 11, 0.04)'
                : 'rgba(239, 68, 68, 0.04)',
          }}
        >
          <Stack spacing={2}>
            <Stack direction={{ xs: 'column', sm: 'row' }} justifyContent="space-between" alignItems={{ sm: 'center' }} spacing={1}>
              <Stack direction="row" spacing={1.5} alignItems="center">
                {latestResult.status === 'SUCCESS' ? (
                  <CheckCircleOutlinedIcon color="success" sx={{ fontSize: 28 }} />
                ) : latestResult.status === 'PARTIAL_SUCCESS' ? (
                  <WarningAmberOutlinedIcon color="warning" sx={{ fontSize: 28 }} />
                ) : (
                  <ErrorOutlinedIcon color="error" sx={{ fontSize: 28 }} />
                )}
                <Box>
                  <Stack direction="row" spacing={1} alignItems="center">
                    <Typography variant="subtitle1" fontWeight={700} color="text.primary">
                      Kết quả Tải lên Danh sách gần nhất
                    </Typography>
                    <Chip
                      label={importStatusLabel(latestResult.status)}
                      size="small"
                      color={
                        latestResult.status === 'SUCCESS'
                          ? 'success'
                          : latestResult.status === 'PARTIAL_SUCCESS'
                          ? 'warning'
                          : 'error'
                      }
                      sx={{ fontWeight: 700, height: 22 }}
                    />
                  </Stack>
                  <Typography variant="caption" color="text.secondary">
                    {latestResult.bookingName} • Lô import #{latestResult.importBatchId?.slice(0, 10)}... •{' '}
                    {latestResult.importedAt ? new Date(latestResult.importedAt).toLocaleTimeString('vi-VN') : ''}
                  </Typography>
                </Box>
              </Stack>

              <Stack direction="row" spacing={1.5} flexWrap="wrap">
                <Box sx={{ px: 1.5, py: 0.5, bgcolor: 'background.paper', borderRadius: 1.5, border: '1px solid', borderColor: 'divider' }}>
                  <Typography variant="caption" color="text.secondary" display="block">Tổng số dòng</Typography>
                  <Typography variant="body2" fontWeight={700}>{latestResult.totalRows ?? 0}</Typography>
                </Box>
                <Box sx={{ px: 1.5, py: 0.5, bgcolor: 'background.paper', borderRadius: 1.5, border: '1px solid', borderColor: 'success.light' }}>
                  <Typography variant="caption" color="success.main" display="block">Thành công</Typography>
                  <Typography variant="body2" fontWeight={700} color="success.main">{latestResult.successCount ?? 0}</Typography>
                </Box>
                {(latestResult.accompanyingTotalRows ?? 0) > 0 && (
                  <Box sx={{ px: 1.5, py: 0.5, bgcolor: 'background.paper', borderRadius: 1.5, border: '1px solid', borderColor: 'info.light' }}>
                    <Typography variant="caption" color="info.main" display="block">GV / PH đi kèm</Typography>
                    <Typography variant="body2" fontWeight={700} color="info.main">
                      {latestResult.accompanyingSuccessCount ?? 0}/{latestResult.accompanyingTotalRows}
                    </Typography>
                  </Box>
                )}
                {(latestResult.failedCount ?? 0) > 0 && (
                  <Box sx={{ px: 1.5, py: 0.5, bgcolor: 'background.paper', borderRadius: 1.5, border: '1px solid', borderColor: 'error.light' }}>
                    <Typography variant="caption" color="error.main" display="block">Lỗi</Typography>
                    <Typography variant="body2" fontWeight={700} color="error.main">{latestResult.failedCount}</Typography>
                  </Box>
                )}
              </Stack>
            </Stack>

            {/* Class Summary breakdown */}
            {latestResult.classSummary?.length > 0 && (
              <>
                <Divider />
                <Box>
                  <Typography variant="caption" fontWeight={700} color="text.secondary" sx={{ textTransform: 'uppercase', mb: 1, display: 'block' }}>
                    Phân bố học sinh theo lớp ({latestResult.classSummary.length} lớp)
                  </Typography>
                  <Stack direction="row" gap={1} flexWrap="wrap">
                    {latestResult.classSummary.map((item) => (
                      <Chip
                        key={`${item.normalizedClassName}-${item.className}`}
                        label={`Lớp ${item.className}: ${item.studentCount} HS`}
                        size="small"
                        sx={{
                          bgcolor: 'background.paper',
                          fontWeight: 600,
                          border: '1px solid',
                          borderColor: 'divider',
                        }}
                      />
                    ))}
                  </Stack>
                </Box>
              </>
            )}

            {latestResult.roleSummary?.length > 0 && (
              <>
                <Divider />
                <Box>
                  <Typography variant="caption" fontWeight={700} color="text.secondary" sx={{ textTransform: 'uppercase', mb: 1, display: 'block' }}>
                    Phân bố GV / PH theo vai trò
                  </Typography>
                  <Stack direction="row" gap={1} flexWrap="wrap">
                    {latestResult.roleSummary.map((item) => (
                      <Chip
                        key={item.participantRole}
                        label={`${accompanyingRoleLabel(item.participantRole)}: ${item.adultCount}`}
                        size="small"
                        color="secondary"
                        variant="outlined"
                        sx={{ fontWeight: 600 }}
                      />
                    ))}
                  </Stack>
                </Box>
              </>
            )}

            {/* Collapsible Error list */}
            {latestResult.errors?.length > 0 && (
              <Box>
                <Stack
                  direction="row"
                  justifyContent="space-between"
                  alignItems="center"
                  sx={{
                    p: 1.5,
                    bgcolor: 'warning.50',
                    borderRadius: 2,
                    border: '1px solid',
                    borderColor: 'warning.light',
                    cursor: 'pointer',
                  }}
                  onClick={() => setShowErrors(!showErrors)}
                >
                  <Stack direction="row" spacing={1} alignItems="center">
                    <WarningAmberOutlinedIcon color="warning" fontSize="small" />
                    <Typography variant="body2" fontWeight={700} color="warning.dark">
                      Phát hiện {latestResult.errors.length} dòng dữ liệu cần kiểm tra lại
                    </Typography>
                  </Stack>
                  <IconButton size="small">
                    {showErrors ? <ExpandLessIcon /> : <ExpandMoreIcon />}
                  </IconButton>
                </Stack>

                <Collapse in={showErrors}>
                  <Box
                    sx={{
                      mt: 1,
                      maxHeight: 220,
                      overflow: 'auto',
                      bgcolor: 'background.paper',
                      borderRadius: 2,
                      border: '1px solid',
                      borderColor: 'divider',
                    }}
                  >
                    <List dense>
                      {latestResult.errors.map((err, index) => (
                        <ListItem
                          key={`${err.rowNumber || 'row'}-${index}`}
                          divider={index < latestResult.errors.length - 1}
                        >
                          <ListItemText
                            primary={`Dòng ${err.rowNumber || 'N/A'}: ${err.message || 'Dữ liệu không hợp lệ'}`}
                            secondary={err.field ? `Cột dữ liệu: ${err.field}` : err.code}
                            primaryTypographyProps={{ variant: 'body2', fontWeight: 600, color: 'error.main' }}
                            secondaryTypographyProps={{ variant: 'caption' }}
                          />
                        </ListItem>
                      ))}
                    </List>
                  </Box>
                </Collapse>
              </Box>
            )}
          </Stack>
        </Card>
      )}
    </Stack>
  )
}

export default RosterSummaryCards
