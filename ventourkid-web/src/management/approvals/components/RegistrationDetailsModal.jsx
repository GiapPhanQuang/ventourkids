import {
  Dialog,
  DialogTitle,
  DialogContent,
  DialogActions,
  Button,
  Grid,
  Typography,
  Divider,
  Box,
  Chip,
  CircularProgress
} from '@mui/material'
import { FileText, Download } from 'lucide-react'
import { useState } from 'react'
import { getProofDocument } from '../api/schoolRegistrationApprovalApi'
import { toast } from 'sonner'
import dayjs from 'dayjs'

const DetailItem = ({ label, value }) => (
  <Box sx={{ mb: 2 }}>
    <Typography variant="body2" color="text.secondary">
      {label}
    </Typography>
    <Typography variant="body1" sx={{ fontWeight: 500 }}>
      {value || 'N/A'}
    </Typography>
  </Box>
)

export default function RegistrationDetailsModal({ open, registration, onClose }) {
  const [loadingDoc, setLoadingDoc] = useState(false)

  if (!registration) return null

  const handleViewDocument = async () => {
    try {
      setLoadingDoc(true)
      const presignedUrl = await getProofDocument(registration.id)
      window.open(presignedUrl, '_blank')
    } catch (error) {
      toast.error('Không thể tải minh chứng')
      console.error(error)
    } finally {
      setLoadingDoc(false)
    }
  }

  const formatDate = (dateString) => {
    if (!dateString) return 'N/A'
    return dayjs(dateString).format('DD/MM/YYYY HH:mm')
  }

  return (
    <Dialog open={open} onClose={onClose} maxWidth="md" fullWidth>
      <DialogTitle sx={{ pb: 1 }}>
        <Typography variant="h6" sx={{ fontWeight: 'bold' }}>
          Chi tiết hồ sơ đăng ký
        </Typography>
      </DialogTitle>
      
      <DialogContent>
        <Grid container spacing={4} sx={{ mt: 1 }}>
          {/* Cột 1: Thông tin người đại diện */}
          <Grid item xs={12} md={6}>
            <Typography variant="subtitle1" color="primary" sx={{ fontWeight: 'bold', mb: 2 }}>
              Thông tin người đại diện
            </Typography>
            <DetailItem label="Họ và tên" value={registration.fullName} />
            <DetailItem label="Email đăng nhập" value={registration.email} />
            <DetailItem label="Số điện thoại" value={registration.phone} />
            <DetailItem label="Chức vụ" value={registration.positionTitle} />
            <DetailItem label="Phòng ban" value={registration.department} />
            <DetailItem label="Lý do tham gia" value={registration.reason} />
          </Grid>

          {/* Cột 2: Thông tin trường học */}
          <Grid item xs={12} md={6}>
            <Typography variant="subtitle1" color="primary" sx={{ fontWeight: 'bold', mb: 2 }}>
              Thông tin trường học
            </Typography>
            <Box sx={{ mb: 2 }}>
              <Chip
                label={registration.existingSchoolSelected ? 'Existing school' : 'New school'}
                size="small"
                color={registration.existingSchoolSelected ? 'success' : 'warning'}
                variant="outlined"
              />
            </Box>
            <DetailItem label="Tên trường" value={registration.schoolName} />
            <DetailItem label="Trạng thái trường" value={registration.schoolStatus} />
            <DetailItem label="Địa chỉ" value={registration.schoolAddress} />
            <DetailItem label="Số ĐT trường" value={registration.schoolPhone} />
            <DetailItem label="Email trường" value={registration.schoolEmail} />
            <DetailItem label="Website" value={registration.websiteUrl} />
            <DetailItem label="Ngày tạo hồ sơ" value={formatDate(registration.submittedAt)} />
          </Grid>

          {/* Cột 3: Trạng thái & Tài liệu */}
          <Grid item xs={12}>
            <Divider sx={{ my: 2 }} />
            <Typography variant="subtitle1" color="primary" sx={{ fontWeight: 'bold', mb: 2 }}>
              Trạng thái & Minh chứng
            </Typography>
            <Grid container spacing={2}>
              <Grid item xs={12} sm={6}>
                <DetailItem label="Trạng thái hiện tại" value={registration.status} />
                {registration.status === 'REVISION_REQUIRED' && (
                  <DetailItem label="Lý do yêu cầu sửa" value={registration.revisionReason} />
                )}
                {registration.status === 'FINAL_REJECTED' && (
                  <DetailItem label="Lý do từ chối" value={registration.revisionReason} />
                )}
              </Grid>
              <Grid item xs={12} sm={6}>
                <Box>
                  <Typography variant="body2" color="text.secondary" sx={{ mb: 1 }}>
                    Tài liệu minh chứng
                  </Typography>
                  <Button
                    variant="outlined"
                    startIcon={loadingDoc ? <CircularProgress size={20} /> : <FileText size={20} />}
                    endIcon={!loadingDoc && <Download size={16} />}
                    onClick={handleViewDocument}
                    disabled={loadingDoc}
                    fullWidth
                    sx={{ justifyContent: 'space-between', textTransform: 'none' }}
                  >
                    Xem tài liệu minh chứng
                  </Button>
                </Box>
              </Grid>
            </Grid>
          </Grid>
        </Grid>
      </DialogContent>
      
      <DialogActions sx={{ px: 3, pb: 3 }}>
        <Button onClick={onClose} variant="contained" color="inherit">
          Đóng
        </Button>
      </DialogActions>
    </Dialog>
  )
}
