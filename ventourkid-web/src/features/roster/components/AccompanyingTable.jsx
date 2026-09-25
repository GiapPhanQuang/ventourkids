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
  Typography,
} from '@mui/material'
import SearchOutlinedIcon from '@mui/icons-material/SearchOutlined'
import PhoneOutlinedIcon from '@mui/icons-material/PhoneOutlined'
import CheckCircleIcon from '@mui/icons-material/CheckCircle'
import SchoolOutlinedIcon from '@mui/icons-material/SchoolOutlined'
import SendIcon from '@mui/icons-material/Send'
import ReplayIcon from '@mui/icons-material/Replay'

const ACCOUNT_STATUS_LABELS = {
  PENDING: 'Chờ tạo tài khoản',
  PROVISIONED: 'Đã tạo tài khoản',
  LINKED_EXISTING: 'Đã liên kết tài khoản',
  FAILED: 'Lỗi tạo tài khoản',
  NOT_REQUIRED: 'Không cần tài khoản',
}

function accountProvisionLabel(status) {
  return ACCOUNT_STATUS_LABELS[status] || ACCOUNT_STATUS_LABELS.PENDING
}

// Invite outcome badge config
const INVITE_BADGE = {
  INVITED: { label: 'Đã mời', color: 'success' },
  RESENT: { label: 'Đã gửi lại', color: 'info' },
  LINKED_EXISTING: { label: 'Đã kích hoạt', color: 'default' },
  SKIPPED_NO_PHONE: { label: 'Thiếu SĐT', color: 'warning' },
  SKIPPED_ROLE: { label: 'Vai trò ko hợp lệ', color: 'warning' },
  FAILED: { label: 'Lỗi', color: 'error' },
}

import AppEmptyView from '../../../shared/components/AppEmptyView'
import { ACCOMPANYING_STATUS_OPTIONS, accompanyingRoleLabel, displayPersonName, rosterStatusLabel } from '../constants'

function getAvatarColor(name = '') {
  const colors = [
    { bg: '#EEF2FF', text: '#4F46E5' },
    { bg: '#ECFDF5', text: '#059669' },
    { bg: '#FFF7ED', text: '#EA580C' },
    { bg: '#FDF2F8', text: '#DB2777' },
    { bg: '#F0F9FF', text: '#0284C7' },
  ]
  let hash = 0
  for (let i = 0; i < name.length; i += 1) {
    hash = name.charCodeAt(i) + ((hash << 5) - hash)
  }
  return colors[Math.abs(hash) % colors.length]
}

function getInitials(name = '') {
  if (!name) return 'NL'
  const parts = name.trim().split(/\s+/)
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase()
  return (parts[0][0] + parts[parts.length - 1][0]).toUpperCase()
}

const ROLE_CHIP_COLOR = {
  TEACHER: 'primary',
  HOMEROOM_TEACHER: 'success',
  ACCOMPANYING_PARENT: 'secondary',
  TOUR_GUIDE: 'info',
  MEDICAL_STAFF: 'warning',
}

export function AccompanyingTable({
  adults,
  visibleAdults,
  loading,
  filters,
  setFilters,
  roleOptions,
  selectedBookingId,
  onRefresh,
  // Invitation props
  operationPlanId,
  selectedIds = [],
  onSelectionChange,
  onInvite,
  onResend,
  inviteStatusMap = {},
}) {
  const selectableAdults = visibleAdults.filter((a) => a.rosterStatus === 'ACTIVE' && ['TEACHER', 'HOMEROOM_TEACHER', 'ACCOMPANYING_PARENT'].includes(a.participantRole))
  const allSelected = selectableAdults.length > 0 && selectableAdults.every((a) => selectedIds.includes(a.id))
  const someSelected = selectableAdults.some((a) => selectedIds.includes(a.id))

  function handleToggleAll() {
    if (!onSelectionChange) return
    if (allSelected) {
      onSelectionChange([])
    } else {
      onSelectionChange(selectableAdults.map((a) => a.id))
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
      <Box sx={{ p: 2.5, bgcolor: 'background.paper' }}>
        <Stack spacing={2}>
          <Stack
            direction={{ xs: 'column', md: 'row' }}
            spacing={2}
            sx={{ justifyContent: 'space-between', alignItems: { md: 'center' } }}
          >
            <Box>
              <Typography variant="h6" color="text.primary" sx={{ fontWeight: 800 }}>
                GV / PH đi kèm theo Booking
              </Typography>
              <Typography variant="body2" color="text.secondary">
                Hiển thị <b>{visibleAdults.length}</b> / <b>{adults.length}</b> người đi kèm
                {selectedIds.length > 0 && (
                  <> · <b>{selectedIds.length}</b> đã chọn</>
                )}
              </Typography>
            </Box>
            <Stack direction="row" spacing={1} sx={{ alignItems: 'center', flexWrap: 'wrap' }}>
              {showInviteFeature && (
                <>
                  <Button
                    id="accompanying-invite-btn"
                    size="small"
                    variant="contained"
                    color="primary"
                    startIcon={<SendIcon />}
                    disabled={selectedIds.length === 0 || loading}
                    onClick={() => onInvite(selectedIds)}
                    sx={{ fontWeight: 700, textTransform: 'none' }}
                  >
                    Mời cài app ({selectedIds.length})
                  </Button>
                  {onResend && (
                    <Button
                      id="accompanying-resend-invite-btn"
                      size="small"
                      variant="outlined"
                      color="primary"
                      startIcon={<ReplayIcon />}
                      disabled={selectedIds.length === 0 || loading}
                      onClick={() => onResend(selectedIds)}
                      sx={{ fontWeight: 700, textTransform: 'none' }}
                    >
                      Gửi lại
                    </Button>
                  )}
                </>
              )}
              {onRefresh && (
                <Chip
                  label="Làm mới"
                  onClick={onRefresh}
                  disabled={!selectedBookingId || loading}
                  variant="outlined"
                  color="primary"
                  sx={{ fontWeight: 600, cursor: 'pointer' }}
                />
              )}
            </Stack>
          </Stack>

          <Stack direction={{ xs: 'column', md: 'row' }} spacing={2}>
            <TextField
              label="Tìm kiếm GV / PH"
              placeholder="Họ tên, SĐT, lớp phụ trách..."
              size="small"
              fullWidth
              value={filters.query}
              onChange={(e) => setFilters((curr) => ({ ...curr, query: e.target.value }))}
              InputProps={{
                startAdornment: (
                  <InputAdornment position="start">
                    <SearchOutlinedIcon fontSize="small" color="action" />
                  </InputAdornment>
                ),
              }}
            />

            <FormControl size="small" sx={{ minWidth: { xs: '100%', md: 200 } }}>
              <InputLabel id="accompanying-role-filter-label">Vai trò</InputLabel>
              <Select
                labelId="accompanying-role-filter-label"
                label="Vai trò"
                value={filters.role}
                onChange={(e) => setFilters((curr) => ({ ...curr, role: e.target.value }))}
              >
                <MenuItem value="">Tất cả vai trò</MenuItem>
                {roleOptions.map((role) => (
                  <MenuItem key={role} value={role}>
                    {accompanyingRoleLabel(role)}
                  </MenuItem>
                ))}
              </Select>
            </FormControl>

            <FormControl size="small" sx={{ minWidth: { xs: '100%', md: 220 } }}>
              <InputLabel id="accompanying-status-filter-label">Trạng thái</InputLabel>
              <Select
                labelId="accompanying-status-filter-label"
                label="Trạng thái"
                value={filters.status}
                onChange={(e) => setFilters((curr) => ({ ...curr, status: e.target.value }))}
              >
                {ACCOMPANYING_STATUS_OPTIONS.map((option) => (
                  <MenuItem key={option.value} value={option.value}>
                    {option.label}
                  </MenuItem>
                ))}
              </Select>
            </FormControl>
          </Stack>
        </Stack>
      </Box>

      {loading ? (
        <Stack direction="row" spacing={1.5} sx={{ alignItems: 'center', justifyContent: 'center', p: 6 }}>
          <CircularProgress size={24} />
          <Typography variant="body2" color="text.secondary" sx={{ fontWeight: 500 }}>
            Đang tải danh sách GV / PH đi kèm...
          </Typography>
        </Stack>
      ) : visibleAdults.length > 0 ? (
        <TableContainer sx={{ maxHeight: 560 }}>
          <Table stickyHeader size="small">
            <TableHead>
              <TableRow>
                {showInviteFeature && (
                  <TableCell padding="checkbox" sx={{ bgcolor: 'grey.50' }}>
                    <Checkbox
                      size="small"
                      checked={allSelected}
                      indeterminate={someSelected && !allSelected}
                      onChange={handleToggleAll}
                      disabled={selectableAdults.length === 0}
                    />
                  </TableCell>
                )}
                <TableCell sx={{ fontWeight: 700, bgcolor: 'grey.50', pl: showInviteFeature ? 0 : 3 }}>Họ tên</TableCell>
                <TableCell sx={{ fontWeight: 700, bgcolor: 'grey.50' }}>Vai trò</TableCell>
                <TableCell sx={{ fontWeight: 700, bgcolor: 'grey.50' }}>SĐT</TableCell>
                <TableCell sx={{ fontWeight: 700, bgcolor: 'grey.50' }}>Lớp phụ trách</TableCell>
                <TableCell sx={{ fontWeight: 700, bgcolor: 'grey.50' }}>Trạng thái</TableCell>
                {showInviteFeature && (
                  <TableCell sx={{ fontWeight: 700, bgcolor: 'grey.50' }}>Lời mời</TableCell>
                )}
                <TableCell sx={{ fontWeight: 700, bgcolor: 'grey.50', pr: 3 }}>Provision</TableCell>
              </TableRow>
            </TableHead>
            <TableBody>
              {visibleAdults.map((adult) => {
                const fullName = displayPersonName(adult.fullName, adult.fullNameMasked, 'N/A')
                const avatarTheme = getAvatarColor(fullName)
                const isInvitable = adult.rosterStatus === 'ACTIVE' && ['TEACHER', 'HOMEROOM_TEACHER', 'ACCOMPANYING_PARENT'].includes(adult.participantRole)
                const isChecked = selectedIds.includes(adult.id)
                const inviteOutcome = inviteStatusMap[adult.id]
                return (
                  <TableRow 
                    key={adult.id} 
                    hover 
                    selected={isChecked}
                    sx={{
                      '&:last-child td, &:last-child th': { border: 0 },
                      transition: 'background-color 0.15s ease',
                      ...(isChecked && { bgcolor: 'primary.50' }),
                    }}
                  >
                    {showInviteFeature && (
                      <TableCell padding="checkbox">
                        <Checkbox
                          size="small"
                          checked={isChecked}
                          disabled={!isInvitable}
                          onChange={() => handleToggleOne(adult.id)}
                        />
                      </TableCell>
                    )}
                    <TableCell sx={{ pl: showInviteFeature ? 0 : 3, py: 1.5 }}>
                      <Stack direction="row" spacing={1.5} sx={{ alignItems: 'center' }}>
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
                          <Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}>
                            <Typography variant="body2" sx={{ fontWeight: 700 }}>
                              {fullName}
                            </Typography>
                            {adult.rowNumber != null && (
                              <Chip
                                label={`#${adult.rowNumber}`}
                                size="small"
                                sx={{ height: 18, fontSize: '0.65rem', fontWeight: 600, bgcolor: 'grey.100' }}
                              />
                            )}
                          </Stack>
                        </Box>
                      </Stack>
                    </TableCell>

                    <TableCell>
                      <Chip
                        label={accompanyingRoleLabel(adult.participantRole)}
                        size="small"
                        color={ROLE_CHIP_COLOR[adult.participantRole] || 'default'}
                        variant="outlined"
                        sx={{ fontWeight: 600 }}
                      />
                    </TableCell>

                    <TableCell>
                      {adult.phone || adult.phoneMasked ? (
                        <Stack direction="row" spacing={0.5} sx={{ alignItems: 'center' }}>
                          <PhoneOutlinedIcon sx={{ color: 'text.secondary', fontSize: 15 }} />
                          <Typography variant="body2" sx={{ fontWeight: 600 }}>
                            {adult.phone || adult.phoneMasked}
                          </Typography>
                        </Stack>
                      ) : (
                        <Typography variant="caption" color="text.secondary">
                          —
                        </Typography>
                      )}
                    </TableCell>

                    <TableCell>
                      {adult.assignedClassName ? (
                        <Chip
                          icon={<SchoolOutlinedIcon sx={{ fontSize: '14px !important' }} />}
                          label={`Lớp ${adult.assignedClassName}`}
                          size="small"
                          sx={{
                            fontWeight: 600,
                            bgcolor: 'info.50',
                            color: 'info.main',
                          }}
                        />
                      ) : (
                        <Typography variant="caption" color="text.secondary">
                          —
                        </Typography>
                      )}
                    </TableCell>

                    <TableCell>
                      <Chip
                        icon={adult.rosterStatus === 'ACTIVE' ? <CheckCircleIcon sx={{ fontSize: '14px !important' }} /> : undefined}
                        label={rosterStatusLabel(adult.rosterStatus)}
                        size="small"
                        color={
                          adult.rosterStatus === 'ACTIVE'
                            ? 'success'
                            : adult.rosterStatus === 'ANONYMIZED'
                            ? 'warning'
                            : 'default'
                        }
                        sx={{ fontWeight: 700, height: 24, fontSize: '0.72rem' }}
                      />
                    </TableCell>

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

                    <TableCell sx={{ pr: 3 }}>
                      <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600 }}>
                        {accountProvisionLabel(adult.accountProvisionStatus)}
                      </Typography>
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
              title="Chưa có GV / PH đi kèm"
              description='Import bằng nút "Import danh sách" ở tab Danh sách phân xe (file HS có cột Số xe / Loại Xe).'
            />
          ) : (
            <AppEmptyView
              title="Chưa chọn Booking"
              description="Vui lòng chọn một booking để xem danh sách giáo viên và phụ huynh đi kèm."
            />
          )}
        </Box>
      )}
    </Paper>
  )
}

export default AccompanyingTable
