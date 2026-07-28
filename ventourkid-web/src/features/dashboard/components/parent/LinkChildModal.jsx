import {
  Alert,
  Box,
  Button,
  CircularProgress,
  Dialog,
  DialogContent,
  DialogTitle,
  IconButton,
  InputAdornment,
  Paper,
  Stack,
  TextField,
  Typography,
} from '@mui/material'
import CloseIcon from '@mui/icons-material/Close'
import SearchOutlinedIcon from '@mui/icons-material/SearchOutlined'
import AddLinkOutlinedIcon from '@mui/icons-material/AddLinkOutlined'
import SchoolOutlinedIcon from '@mui/icons-material/SchoolOutlined'
import CalendarMonthOutlinedIcon from '@mui/icons-material/CalendarMonthOutlined'

function formatDate(value) {
  if (!value) return '-'
  return new Intl.DateTimeFormat('vi-VN').format(new Date(value))
}

function LinkChildModal({
  open,
  onClose,
  query,
  onQueryChange,
  onSearch,
  searching,
  candidates = [],
  linkError,
  linkingId,
  onLink,
}) {
  const handleKeyDown = (event) => {
    if (event.key === 'Enter') {
      event.preventDefault()
      onSearch()
    }
  }

  return (
    <Dialog
      open={open}
      onClose={onClose}
      maxWidth="md"
      fullWidth
      PaperProps={{
        sx: {
          borderRadius: 4,
          boxShadow: '0 25px 50px -12px rgba(0, 0, 0, 0.25)',
          overflow: 'hidden',
        },
      }}
    >
      <DialogTitle
        sx={{
          px: 3,
          pt: 3,
          pb: 2,
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'space-between',
          borderBottom: '1px solid',
          borderColor: 'divider',
        }}
      >
        <Box>
          <Typography variant="h6" sx={{ fontWeight: 800 }}>
            Liên kết học sinh
          </Typography>
          <Typography variant="body2" color="text.secondary">
            Tìm học sinh đủ điều kiện theo số điện thoại trong hồ sơ phụ huynh.
          </Typography>
        </Box>
        <IconButton onClick={onClose} size="small">
          <CloseIcon />
        </IconButton>
      </DialogTitle>

      <DialogContent sx={{ p: 3 }}>
        <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1.5} sx={{ mb: 3 }}>
          <TextField
            fullWidth
            value={query}
            onChange={(event) => onQueryChange(event.target.value)}
            onKeyDown={handleKeyDown}
            placeholder="Tên học sinh, lớp, hoặc mã định danh UUID..."
            size="medium"
            InputProps={{
              startAdornment: (
                <InputAdornment position="start">
                  <SearchOutlinedIcon color="action" />
                </InputAdornment>
              ),
              sx: { borderRadius: 2.5 },
            }}
          />
          <Button
            variant="contained"
            onClick={onSearch}
            disabled={searching}
            sx={{
              minWidth: 130,
              borderRadius: 2.5,
              fontWeight: 700,
              textTransform: 'none',
              px: 3,
            }}
          >
            {searching ? <CircularProgress size={20} color="inherit" /> : 'Tìm kiếm'}
          </Button>
        </Stack>

        {linkError && (
          <Alert severity="warning" sx={{ mb: 2.5, borderRadius: 2 }}>
            {linkError}
          </Alert>
        )}

        <Box sx={{ minHeight: 200, maxHeight: 420, overflowY: 'auto', pr: 0.5 }}>
          {candidates.length === 0 ? (
            <Box
              sx={{
                py: 6,
                textAlign: 'center',
                color: 'text.secondary',
                bgcolor: 'grey.50',
                borderRadius: 3,
                border: '1px dashed',
                borderColor: 'divider',
              }}
            >
              <SearchOutlinedIcon sx={{ fontSize: 48, color: 'grey.400', mb: 1 }} />
              <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>
                Chưa có kết quả tìm kiếm
              </Typography>
              <Typography variant="body2" color="text.secondary">
                Hãy nhập tên hoặc mã học sinh rồi bấm Tìm kiếm để xem học sinh có thể liên kết.
              </Typography>
            </Box>
          ) : (
            <Stack spacing={2}>
              {candidates.map((candidate) => {
                const linkKey = `${candidate.operationPlanId}:${candidate.rosterStudentId}`
                const isLinking = linkingId === linkKey

                return (
                  <Paper
                    key={linkKey}
                    elevation={0}
                    sx={{
                      p: 2.5,
                      borderRadius: 3,
                      border: '1px solid',
                      borderColor: candidate.alreadyLinked ? 'success.light' : 'divider',
                      bgcolor: candidate.alreadyLinked ? 'rgba(16, 185, 129, 0.03)' : 'background.paper',
                    }}
                  >
                    <Stack
                      direction={{ xs: 'column', sm: 'row' }}
                      spacing={2}
                      sx={{
                        justifyContent: 'space-between',
                        alignItems: { xs: 'flex-start', sm: 'center' },
                      }}
                    >
                      <Box sx={{ flex: 1, minWidth: 0 }}>
                        <Typography variant="subtitle1" noWrap sx={{ fontWeight: 800 }}>
                          {candidate.fullName}
                        </Typography>
                        <Stack direction="row" spacing={2} sx={{ mt: 0.5, color: 'text.secondary' }}>
                          <Stack direction="row" spacing={0.5} sx={{ alignItems: 'center' }}>
                            <SchoolOutlinedIcon sx={{ fontSize: 16 }} />
                            <Typography variant="body2">
                              {candidate.className || 'Học sinh'} - {candidate.schoolName || 'Trường'}
                            </Typography>
                          </Stack>
                          <Stack direction="row" spacing={0.5} sx={{ alignItems: 'center' }}>
                            <CalendarMonthOutlinedIcon sx={{ fontSize: 16 }} />
                            <Typography variant="body2">
                              {formatDate(candidate.plannedDate)}
                            </Typography>
                          </Stack>
                        </Stack>
                        <Typography variant="caption" sx={{ color: 'primary.main', fontWeight: 700, mt: 0.5, display: 'block' }}>
                          Chuyến: {candidate.tourName || 'Chuyến đi trải nghiệm'}
                        </Typography>
                      </Box>

                      <Button
                        variant={candidate.alreadyLinked ? 'outlined' : 'contained'}
                        color={candidate.alreadyLinked ? 'success' : 'primary'}
                        startIcon={
                          isLinking ? (
                            <CircularProgress size={16} color="inherit" />
                          ) : (
                            <AddLinkOutlinedIcon />
                          )
                        }
                        disabled={candidate.alreadyLinked || isLinking}
                        onClick={() => onLink(candidate)}
                        sx={{
                          borderRadius: 2,
                          fontWeight: 700,
                          textTransform: 'none',
                          minWidth: 160,
                          px: 2.5,
                        }}
                      >
                        {candidate.alreadyLinked ? 'Đã liên kết' : isLinking ? 'Đang liên kết...' : 'Liên kết học sinh'}
                      </Button>
                    </Stack>
                  </Paper>
                )
              })}
            </Stack>
          )}
        </Box>
      </DialogContent>
    </Dialog>
  )
}

export default LinkChildModal
