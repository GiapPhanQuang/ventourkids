import { Box, Paper, Stack, Typography } from '@mui/material'
import FingerprintOutlinedIcon from '@mui/icons-material/FingerprintOutlined'
import ShieldOutlinedIcon from '@mui/icons-material/ShieldOutlined'
import SupportAgentOutlinedIcon from '@mui/icons-material/SupportAgentOutlined'

import PublicLegalLayout from '../components/PublicLegalLayout'

const toc = [
  { id: 'privacy-scope', label: '1. Phạm vi áp dụng' },
  { id: 'privacy-data', label: '2. Dữ liệu thu thập' },
  { id: 'privacy-rights', label: '8. Quyền của người dùng' },
  { id: 'privacy-cookies', label: '11. Cookies' },
  { id: 'privacy-contact', label: '14. Liên hệ' },
]

function Section({ id, title, children }) {
  return (
    <Box className="legal-section" component="section" id={id}>
      <Typography color="#0D1B2A" variant="h5" sx={{ fontWeight: 700 }}>{title}</Typography>
      <Box sx={{ bgcolor: 'divider', height: 1, my: 1.5 }} />
      {children}
    </Box>
  )
}

function PrivacyPolicyPage() {
  return (
    <PublicLegalLayout
      icon={<ShieldOutlinedIcon sx={{ fontSize: 64 }} />}
      noticeItems={[
        'Dữ liệu sinh trắc học và định vị chỉ được xử lý trong phạm vi được phép.',
        'Phụ huynh có thể quản lý sự chấp thuận riêng cho từng tính năng.',
        'Dữ liệu nhạy cảm được giới hạn truy cập theo vai trò và lưu vết kiểm toán.',
      ]}
      noticeTitle="Tóm tắt nhanh"
      summary="VentourKids minh bạch cách thu thập, sử dụng và bảo vệ dữ liệu trong suốt quá trình tổ chức, giám sát và vận hành tour học đường."
      title="Chính sách bảo mật"
      toc={toc}
    >
      <Section id="privacy-scope" title="1. Phạm vi áp dụng">
        <Typography component="p">
          Chính sách này áp dụng cho người dùng VentourKids, bao gồm phụ huynh, học sinh, nhân sự nhà trường và đội ngũ vận hành tour khi sử dụng ứng dụng di động, cổng web và thiết bị theo dõi được cấp phép.
        </Typography>
      </Section>

      <Section id="privacy-data" title="2. Dữ liệu thu thập">
        <Typography component="p">Để hỗ trợ an toàn và vận hành tour, hệ thống có thể xử lý các nhóm dữ liệu sau:</Typography>
        <Stack spacing={1.5} sx={{ mt: 2 }}>
          <Paper elevation={0} sx={{ bgcolor: '#F5F3F4', border: '1px solid', borderColor: 'divider', p: 2 }}>
            <Typography color="#0D1B2A" variant="subtitle2" sx={{ fontWeight: 700 }}>Thông tin định danh cơ bản</Typography>
            <Typography component="p" sx={{ mb: '0 !important', mt: 0.75 }} variant="body2">
              Tài khoản người dùng, danh sách học sinh do trường quản lý và số CCCD/mã định danh khi có. Trường hợp không có CCCD, hệ thống có thể dùng mã học sinh, ngày sinh và số điện thoại phụ huynh đã đăng ký để xác thực liên kết.
            </Typography>
          </Paper>
          <Paper elevation={0} sx={{ bgcolor: '#F5F3F4', border: '1px solid', borderColor: 'divider', borderLeft: '4px solid #2B6CB0', p: 2 }}>
            <Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}>
              <FingerprintOutlinedIcon color="primary" />
              <Typography color="#0D1B2A" variant="subtitle2" sx={{ fontWeight: 700 }}>Sinh trắc học và theo dõi</Typography>
            </Stack>
            <Typography component="p" sx={{ mb: '0 !important', mt: 0.75 }} variant="body2">
              Dữ liệu khuôn mặt phục vụ hỗ trợ điểm danh chỉ được xử lý khi phụ huynh đồng ý (consent). Vị trí GPS xe, media nội bộ và livestream nội bộ là điều kiện vận hành của chuyến đi (không dùng quảng cáo công khai) và được thông báo trong điều khoản chuyến.
            </Typography>
          </Paper>
        </Stack>
      </Section>

      <Section id="privacy-rights" title="8. Quyền của người dùng">
        <Typography component="p">
          Người dùng có thể yêu cầu truy cập, chỉnh sửa thông tin, quản lý hoặc thu hồi sự chấp thuận, hủy liên kết tài khoản phụ huynh–học sinh và gửi yêu cầu xem xét/xóa dữ liệu trong phạm vi cho phép. Việc hủy tài khoản phụ huynh không tự động xóa roster thuộc quyền quản lý của trường hoặc hồ sơ bắt buộc phải lưu vì an toàn và kiểm toán.
        </Typography>
      </Section>

      <Section id="privacy-cookies" title="11. Cookies">
        <Typography component="p">
          Cổng web sử dụng dữ liệu phiên cần thiết để duy trì trạng thái đăng nhập và bảo vệ tài khoản. Cookies không thiết yếu, nếu được áp dụng, sẽ có cơ chế thông báo và lựa chọn phù hợp.
        </Typography>
      </Section>

      <Section id="privacy-contact" title="14. Liên hệ bộ phận bảo mật">
        <Paper elevation={0} sx={{ bgcolor: '#F0EDEE', p: 2 }}>
          <Stack direction="row" spacing={2} sx={{ alignItems: 'center' }}>
            <SupportAgentOutlinedIcon color="primary" sx={{ fontSize: 36 }} />
            <Box>
              <Typography color="#0D1B2A" sx={{ fontWeight: 700 }}>Bộ phận Bảo mật dữ liệu</Typography>
              <Typography color="text.secondary" variant="body2">privacy@ventourkids.vn • Thông tin liên hệ chính thức sẽ được xác nhận trước khi phát hành.</Typography>
            </Box>
          </Stack>
        </Paper>
      </Section>
    </PublicLegalLayout>
  )
}

export default PrivacyPolicyPage
