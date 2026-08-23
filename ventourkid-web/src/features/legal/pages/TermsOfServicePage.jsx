import { Box, Typography } from '@mui/material'
import GavelOutlinedIcon from '@mui/icons-material/GavelOutlined'

import PublicLegalLayout from '../components/PublicLegalLayout'

const toc = [
  { id: 'terms-acceptance', label: '1. Chấp nhận điều khoản' },
  { id: 'terms-scope', label: '2. Phạm vi dịch vụ' },
  { id: 'terms-account', label: '3. Tài khoản người dùng' },
  { id: 'terms-liability', label: '4. Miễn trừ & giới hạn' },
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

function TermsOfServicePage() {
  return (
    <PublicLegalLayout
      icon={<GavelOutlinedIcon sx={{ fontSize: 64 }} />}
      noticeItems={[
        'VentourKids hỗ trợ quản lý an toàn, không thay thế sự giám sát trực tiếp.',
        'Kế hoạch chính thức và quy trình của nhà trường/đơn vị vận hành luôn được ưu tiên.',
        'Các tính năng SOS, định vị và AI là công cụ hỗ trợ, không thay thế quy trình khẩn cấp.',
      ]}
      noticeTitle="Điểm cần lưu ý"
      summary="Các điều khoản này quy định cách sử dụng cổng web, ứng dụng và những tính năng hỗ trợ vận hành tour của VentourKids."
      title="Điều khoản sử dụng"
      toc={toc}
    >
      <Section id="terms-acceptance" title="1. Chấp nhận điều khoản">
        <Typography component="p">
          Bằng việc tạo tài khoản hoặc sử dụng nền tảng VentourKids, bạn đồng ý tuân thủ các Điều khoản sử dụng này. Nếu không đồng ý với bất kỳ nội dung nào, vui lòng ngừng sử dụng dịch vụ và liên hệ đơn vị quản lý tài khoản để được hỗ trợ.
        </Typography>
      </Section>

      <Section id="terms-scope" title="2. Phạm vi dịch vụ">
        <Typography component="p">
          VentourKids cung cấp công cụ hỗ trợ quản lý học sinh trong các chuyến tham quan, bao gồm yêu cầu/đặt tour, roster và hồ sơ, điểm danh (khuôn mặt khi có đồng thuận), vị trí điện thoại HDV, thông báo sự cố, media nội bộ và báo cáo vận hành. Nền tảng là hệ thống hỗ trợ và không cam kết loại bỏ hoàn toàn mọi rủi ro trong thực tế.
        </Typography>
      </Section>

      <Section id="terms-account" title="3. Tài khoản người dùng">
        <Typography component="p">
          Người dùng phải cung cấp thông tin chính xác, bảo vệ thông tin đăng nhập và chỉ thao tác trong vai trò/quyền được cấp. Nghiêm cấm chia sẻ tài khoản, mạo danh, vượt quyền, truy cập trái phép dữ liệu trẻ em hoặc sử dụng dữ liệu theo dõi và media ngoài mục đích được phê duyệt.
        </Typography>
      </Section>

      <Section id="terms-liability" title="4. Miễn trừ trách nhiệm & Giới hạn">
        <Typography component="p">
          VentourKids được cung cấp như một nền tảng hỗ trợ vận hành. Khả năng hoạt động có thể bị ảnh hưởng bởi kết nối mạng, thiết bị, dịch vụ bên thứ ba hoặc sự kiện ngoài phạm vi kiểm soát hợp lý. Nội dung giới hạn trách nhiệm chính thức phải được bộ phận pháp lý xác nhận và không loại trừ các quyền không thể bị loại trừ theo quy định áp dụng.
        </Typography>
      </Section>
    </PublicLegalLayout>
  )
}

export default TermsOfServicePage
