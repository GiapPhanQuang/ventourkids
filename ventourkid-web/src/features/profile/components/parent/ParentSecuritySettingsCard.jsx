import { useState } from 'react'
import {
  Box,
  Button,
  Card,
  CardContent,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Divider,
  List,
  ListItem,
  ListItemText,
  Stack,
  Switch,
  Typography,
} from '@mui/material'
import NotificationsActiveOutlinedIcon from '@mui/icons-material/NotificationsActiveOutlined'
import SecurityOutlinedIcon from '@mui/icons-material/SecurityOutlined'
import LogoutOutlinedIcon from '@mui/icons-material/LogoutOutlined'
import { useNavigate } from 'react-router-dom'
import { logout } from '../../../auth/api/authApi'
import { useAuthStore } from '../../../auth/store/authStore'

function ParentSecuritySettingsCard() {
  const navigate = useNavigate()
  const clearSession = useAuthStore((state) => state.clearSession)

  const [faceAlerts, setFaceAlerts] = useState(true)
  const [photoAlerts, setPhotoAlerts] = useState(true)
  const [scheduleAlerts, setScheduleAlerts] = useState(true)

  const [confirmLogoutOpen, setConfirmLogoutOpen] = useState(false)
  const [loggingOut, setLoggingOut] = useState(false)

  const handleConfirmLogout = async () => {
    setLoggingOut(true)
    try {
      await logout()
    } catch {
      // ignore network error during logout
    } finally {
      clearSession()
      navigate('/login', { replace: true })
    }
  }

  return (
    <Stack spacing={3}>
      {/* Notification Settings Card */}
      <Card elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 4 }}>
        <CardContent sx={{ p: { xs: 3, md: 4 } }}>
          <Stack direction="row" spacing={1.5} sx={{ alignItems: 'center', mb: 3 }}>
            <Box
              sx={{
                width: 44,
                height: 44,
                borderRadius: 2.5,
                bgcolor: 'rgba(244, 114, 182, 0.12)',
                color: '#EC4899',
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'center',
              }}
            >
              <NotificationsActiveOutlinedIcon />
            </Box>
            <Box>
              <Typography variant="h6" sx={{ fontWeight: 800 }}>
                Tùy chỉnh Thông báo An toàn
              </Typography>
              <Typography variant="body2" color="text.secondary">
                Lựa chọn nhận cảnh báo từ hệ thống giám sát hành trình và hình ảnh của con
              </Typography>
            </Box>
          </Stack>

          <Divider sx={{ mb: 1 }} />

          <List disablePadding>
            <ListItem
              disableGutters
              sx={{ py: 2, borderBottom: '1px solid', borderColor: 'divider' }}
              secondaryAction={
                <Switch
                  checked={faceAlerts}
                  onChange={(e) => setFaceAlerts(e.target.checked)}
                  color="primary"
                />
              }
            >
              <ListItemText
                primary={
                  <Typography variant="subtitle2" sx={{ fontWeight: 800 }}>
                    Cảnh báo điểm danh Face ID AI
                  </Typography>
                }
                secondary="Nhận thông báo tức thì khi hệ thống AI nhận diện con lên/xuống xe đúng giờ"
              />
            </ListItem>

            <ListItem
              disableGutters
              sx={{ py: 2, borderBottom: '1px solid', borderColor: 'divider' }}
              secondaryAction={
                <Switch
                  checked={photoAlerts}
                  onChange={(e) => setPhotoAlerts(e.target.checked)}
                  color="primary"
                />
              }
            >
              <ListItemText
                primary={
                  <Typography variant="subtitle2" sx={{ fontWeight: 800 }}>
                    Khoảnh khắc hình ảnh được duyệt
                  </Typography>
                }
                secondary="Nhận thông báo khi trưởng đoàn kiểm duyệt và chia sẻ hình ảnh mới của con"
              />
            </ListItem>

            <ListItem
              disableGutters
              sx={{ py: 2 }}
              secondaryAction={
                <Switch
                  checked={scheduleAlerts}
                  onChange={(e) => setScheduleAlerts(e.target.checked)}
                  color="primary"
                />
              }
            >
              <ListItemText
                primary={
                  <Typography variant="subtitle2" sx={{ fontWeight: 800 }}>
                    Cập nhật lịch trình & thông báo đoàn
                  </Typography>
                }
                secondary="Nhận tin tức quan trọng, thay đổi điểm dừng hoặc thông báo khẩn cấp từ trưởng đoàn"
              />
            </ListItem>
          </List>
        </CardContent>
      </Card>

      {/* Account Security & Logout Card */}
      <Card elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 4 }}>
        <CardContent sx={{ p: { xs: 3, md: 4 } }}>
          <Stack direction="row" spacing={1.5} sx={{ alignItems: 'center', mb: 3 }}>
            <Box
              sx={{
                width: 44,
                height: 44,
                borderRadius: 2.5,
                bgcolor: 'rgba(239, 68, 68, 0.1)',
                color: 'error.main',
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'center',
              }}
            >
              <SecurityOutlinedIcon />
            </Box>
            <Box>
              <Typography variant="h6" sx={{ fontWeight: 800 }}>
                Bảo mật phiên đăng nhập
              </Typography>
              <Typography variant="body2" color="text.secondary">
                Quản lý quyền riêng tư và phiên truy cập tài khoản phụ huynh
              </Typography>
            </Box>
          </Stack>

          <Divider sx={{ mb: 3 }} />

          <Stack
            direction={{ xs: 'column', sm: 'row' }}
            spacing={2}
            sx={{ alignItems: { xs: 'flex-start', sm: 'center' }, justifyContent: 'space-between' }}
          >
            <Box>
              <Typography variant="subtitle2" sx={{ fontWeight: 800 }}>
                Đăng xuất khỏi thiết bị
              </Typography>
              <Typography variant="body2" color="text.secondary">
                Kết thúc phiên truy cập an toàn trên trình duyệt hiện tại
              </Typography>
            </Box>

            <Button
              variant="outlined"
              color="error"
              startIcon={<LogoutOutlinedIcon />}
              onClick={() => setConfirmLogoutOpen(true)}
              sx={{
                borderRadius: 3,
                fontWeight: 700,
                px: 3,
              }}
            >
              Đăng xuất tài khoản
            </Button>
          </Stack>
        </CardContent>
      </Card>

      {/* Logout Confirmation Dialog */}
      <Dialog
        open={confirmLogoutOpen}
        onClose={() => setConfirmLogoutOpen(false)}
        PaperProps={{
          sx: { borderRadius: 4, p: 1, maxWidth: 420 },
        }}
      >
        <DialogTitle sx={{ fontWeight: 800 }}>Xác nhận đăng xuất</DialogTitle>
        <DialogContent>
          <Typography variant="body2" color="text.secondary">
            Phụ huynh có chắc chắn muốn đăng xuất khỏi ứng dụng giám sát an toàn VentourKids không?
          </Typography>
        </DialogContent>
        <DialogActions sx={{ p: 2 }}>
          <Button
            onClick={() => setConfirmLogoutOpen(false)}
            sx={{ fontWeight: 700, borderRadius: 2.5 }}
          >
            Hủy bỏ
          </Button>
          <Button
            variant="contained"
            color="error"
            onClick={handleConfirmLogout}
            disabled={loggingOut}
            sx={{ fontWeight: 800, borderRadius: 2.5, px: 3 }}
          >
            {loggingOut ? 'Đang xuất...' : 'Đăng xuất ngay'}
          </Button>
        </DialogActions>
      </Dialog>
    </Stack>
  )
}

export default ParentSecuritySettingsCard
