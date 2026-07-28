import {
  Dialog,
  DialogTitle,
  DialogContent,
  List,
  ListItemButton,
  ListItemIcon,
  ListItemText,
  Typography,
  Box,
} from '@mui/material'
import LiveTvOutlinedIcon from '@mui/icons-material/LiveTvOutlined'
import dayjs from 'dayjs'

function formatSubtitle(session) {
  const parts = []
  if (session.checkpointName) parts.push(session.checkpointName)
  if (session.vehicleLabel) parts.push(session.vehicleLabel)
  return parts.length ? parts.join(' • ') : 'Đang phát sóng'
}

function ParentLivestreamPickerDialog({ open, sessions = [], onClose, onSelect }) {
  return (
    <Dialog open={open} onClose={onClose} maxWidth="sm" fullWidth>
      <DialogTitle sx={{ fontWeight: 800 }}>Chọn luồng phát sóng</DialogTitle>
      <DialogContent sx={{ pt: 0 }}>
        <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
          Có {sessions.length} livestream đang diễn ra
        </Typography>
        <List disablePadding>
          {sessions.map((session) => (
            <ListItemButton
              key={session.sessionId}
              onClick={() => onSelect(session)}
              sx={{
                border: '1px solid',
                borderColor: 'divider',
                borderRadius: 2,
                mb: 1,
              }}
            >
              <ListItemIcon sx={{ minWidth: 40 }}>
                <Box
                  sx={{
                    width: 36,
                    height: 36,
                    borderRadius: 1.5,
                    bgcolor: 'error.50',
                    color: 'error.main',
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'center',
                  }}
                >
                  <LiveTvOutlinedIcon fontSize="small" />
                </Box>
              </ListItemIcon>
              <ListItemText
                primary={session.title || session.tourName}
                secondary={
                  <>
                    {formatSubtitle(session)}
                    {session.startedAt && (
                      <Typography component="span" variant="caption" color="text.disabled" sx={{ display: 'block' }}>
                        Bắt đầu {dayjs(session.startedAt).format('HH:mm')}
                      </Typography>
                    )}
                  </>
                }
                primaryTypographyProps={{ fontWeight: 700 }}
              />
            </ListItemButton>
          ))}
        </List>
      </DialogContent>
    </Dialog>
  )
}

export default ParentLivestreamPickerDialog
