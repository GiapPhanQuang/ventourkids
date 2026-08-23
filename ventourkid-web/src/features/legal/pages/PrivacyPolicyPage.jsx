import { Box, Paper, Stack, Typography } from '@mui/material'
import FingerprintOutlinedIcon from '@mui/icons-material/FingerprintOutlined'
import ShieldOutlinedIcon from '@mui/icons-material/ShieldOutlined'
import SupportAgentOutlinedIcon from '@mui/icons-material/SupportAgentOutlined'
import TimerOutlinedIcon from '@mui/icons-material/TimerOutlined'
import ChildCareOutlinedIcon from '@mui/icons-material/ChildCareOutlined'

import PublicLegalLayout from '../components/PublicLegalLayout'

const toc = [
  { id: 'privacy-scope', label: '1. Phạm vi áp dụng' },
  { id: 'privacy-data', label: '2. Dữ liệu thu thập' },
  { id: 'privacy-purpose', label: '3. Mục đích xử lý' },
  { id: 'privacy-consent', label: '4. Đồng ý theo mục đích' },
  { id: 'privacy-children', label: '5. Đồng ý trẻ em' },
  { id: 'privacy-ai', label: '6. Trí tuệ nhân tạo và sinh trắc học' },
  { id: 'privacy-retention', label: '7. Lưu trữ và khử nhận dạng' },
  { id: 'privacy-rights', label: '8. Quyền của người dùng' },
  { id: 'privacy-share', label: '9. Chia sẻ dữ liệu' },
  { id: 'privacy-incident', label: '10. Sự cố dữ liệu' },
  { id: 'privacy-cookies', label: '11. Cookie' },
  { id: 'privacy-contact', label: '12. Liên hệ' },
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
        'Phụ huynh quản lý đồng ý riêng cho khuôn mặt, ảnh/video và phát sóng trực tiếp. Định vị là GPS điện thoại HDV, không phải thiết bị gắn học sinh.',
        'Sau tour: khuôn mặt khoảng 24 giờ xóa cứng; ảnh/video và định vị khoảng 30 ngày; danh sách học sinh được khử nhận dạng.',
        'VentourKids không bán dữ liệu cá nhân.',
      ]}
      noticeTitle="Tóm tắt nhanh"
      summary="VentourKids minh bạch cách thu thập, sử dụng, lưu trữ và bảo vệ dữ liệu cá nhân (gồm dữ liệu trẻ em) trong suốt quá trình tổ chức, giám sát và vận hành tour học đường, bám Luật Bảo vệ dữ liệu cá nhân số 91/2025/QH15 và Nghị định số 356/2025/NĐ-CP."
      title="Chính sách bảo vệ dữ liệu cá nhân"
      toc={toc}
    >
      <Section id="privacy-scope" title="1. Phạm vi áp dụng">
        <Typography component="p">
          Chính sách này áp dụng khi bạn sử dụng VentourKids (cổng web, dịch vụ máy chủ, ứng dụng hiện trường), bao gồm phụ huynh hoặc người giám hộ, học sinh, nhân sự nhà trường, hướng dẫn viên và đội ngũ vận hành tour.
        </Typography>
        <Typography component="p">
          VentourKids xử lý dữ liệu để phục vụ tour trải nghiệm học đường theo thỏa thuận với nhà trường hoặc đơn vị tổ chức. Bản đầy đủ nội bộ dự án: tài liệu VK-PDP-001 trong kho chính sách dự án.
        </Typography>
      </Section>

      <Section id="privacy-data" title="2. Dữ liệu thu thập">
        <Typography component="p">Để hỗ trợ an toàn và vận hành tour, hệ thống có thể xử lý các nhóm dữ liệu sau:</Typography>
        <Stack spacing={1.5} sx={{ mt: 2 }}>
          <Paper elevation={0} sx={{ bgcolor: '#F5F3F4', border: '1px solid', borderColor: 'divider', p: 2 }}>
            <Typography color="#0D1B2A" variant="subtitle2" sx={{ fontWeight: 700 }}>Thông tin định danh và danh sách học sinh</Typography>
            <Typography component="p" sx={{ mb: '0 !important', mt: 0.75 }} variant="body2">
              Tài khoản người dùng; danh sách học sinh do trường cung cấp (họ tên, ngày sinh, lớp, mã học sinh); thông tin liên hệ phụ huynh trên danh sách; ghi chú y tế khẩn cấp khi được cung cấp.
            </Typography>
          </Paper>
          <Paper elevation={0} sx={{ bgcolor: '#F5F3F4', border: '1px solid', borderColor: 'divider', borderLeft: '4px solid #2B6CB0', p: 2 }}>
            <Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}>
              <FingerprintOutlinedIcon color="primary" />
              <Typography color="#0D1B2A" variant="subtitle2" sx={{ fontWeight: 700 }}>Sinh trắc học, vị trí, ảnh và video</Typography>
            </Stack>
            <Typography component="p" sx={{ mb: '0 !important', mt: 0.75 }} variant="body2">
              Ảnh đăng ký khuôn mặt và đặc trưng khuôn mặt (khi có đồng ý); vị trí điện thoại hướng dẫn viên (không phải vị trí xe hay từng học sinh); ảnh/video tour, phát sóng nội bộ; điểm danh, sự cố và nhật ký kiểm toán.
            </Typography>
          </Paper>
        </Stack>
      </Section>

      <Section id="privacy-purpose" title="3. Mục đích xử lý">
        <Typography component="p">Dữ liệu chỉ được dùng cho:</Typography>
        <Typography component="ul" sx={{ pl: 2 }}>
          <li>Cung cấp dịch vụ đặt chỗ, danh sách học sinh, kế hoạch và điểm danh tour;</li>
          <li>Bảo đảm an toàn (theo dõi điện thoại HDV của đoàn, hỗ trợ điểm danh, ảnh/video và phát sóng giám sát, xử lý sự cố y tế);</li>
          <li>Liên lạc và thông báo tới phụ huynh, nhà trường, điều hành trong phạm vi phân quyền;</li>
          <li>Tuân thủ pháp luật, lưu vết kiểm toán; thống kê đã khử nhận dạng để cải thiện vận hành.</li>
        </Typography>
        <Typography component="p">
          VentourKids <strong>không bán</strong> dữ liệu cá nhân và không dùng dữ liệu trẻ em để quảng cáo cho bên thứ ba.
        </Typography>
      </Section>

      <Section id="privacy-consent" title="4. Đồng ý theo mục đích">
        <Typography component="p">
          Các phạm vi nhạy cảm được tách riêng. Im lặng không được coi là đồng ý. Bạn có thể rút đồng ý bất kỳ lúc nào; hệ thống sẽ ngừng xử lý mới và xóa hoặc ẩn dữ liệu dẫn xuất trong phạm vi kỹ thuật cho phép.
        </Typography>
        <Stack spacing={1} sx={{ mt: 1.5 }}>
          {[
            ['Khuôn mặt', 'Đăng ký khuôn mặt và hỗ trợ điểm danh'],
            ['Ảnh và video', 'Xuất hiện hoặc gắn nhận diện trên ảnh, video tour'],
            ['Phát sóng trực tiếp', 'Xuất hiện trên phát sóng nội bộ phục vụ giám sát'],
            ['Vị trí điện thoại HDV', 'Định vị máy HDV đang cầm trong thời gian chuyến — không gắn lên học sinh hay xe'],
          ].map(([ten, moTa]) => (
            <Paper key={ten} elevation={0} sx={{ bgcolor: '#F5F3F4', border: '1px solid', borderColor: 'divider', px: 2, py: 1.25 }}>
              <Typography variant="body2"><strong>{ten}</strong> — {moTa}</Typography>
            </Paper>
          ))}
        </Stack>
      </Section>

      <Section id="privacy-children" title="5. Đồng ý đối với trẻ em">
        <Paper elevation={0} sx={{ bgcolor: '#F5F3F4', border: '1px solid', borderColor: 'divider', borderLeft: '4px solid #2B6CB0', p: 2 }}>
          <Stack direction="row" spacing={1} sx={{ alignItems: 'flex-start' }}>
            <ChildCareOutlinedIcon color="primary" sx={{ mt: 0.25 }} />
            <Box>
              <Typography component="p" sx={{ mb: 1 }} variant="body2">
                Dưới 7 tuổi: đồng ý của cha mẹ hoặc người giám hộ. Từ 7 đến dưới 16 tuổi: cần đồng ý của người học và cha mẹ hoặc người giám hộ khi thu thập trực tiếp từ người học. Từ 16 tuổi: người học tự quyết định (tour do trường tổ chức vẫn có thể yêu cầu xác nhận phụ huynh cho ủy quyền tham gia).
              </Typography>
              <Typography component="p" sx={{ mb: '0 !important' }} variant="body2">
                Với tour tiểu học và trung học cơ sở trên VentourKids, ủy quyền hoặc đồng ý của phụ huynh là điều kiện mặc định trước khi bật khuôn mặt, ảnh/video hoặc phát sóng trực tiếp.
              </Typography>
            </Box>
          </Stack>
        </Paper>
      </Section>

      <Section id="privacy-ai" title="6. Trí tuệ nhân tạo và sinh trắc học">
        <Typography component="p">
          Thuật toán nhận diện khuôn mặt được dùng để <strong>hỗ trợ</strong> điểm danh và/hoặc gắn ảnh, video với học sinh đã đăng ký khuôn mặt. Kết quả thuật toán không thay thế điểm danh hoặc đếm sĩ số thủ công của nhân sự hiện trường. Phụ huynh có thể từ chối hoặc rút đồng ý khuôn mặt hoặc ảnh/video bất kỳ lúc nào.
        </Typography>
      </Section>

      <Section id="privacy-retention" title="7. Lưu trữ, xóa và khử nhận dạng">
        <Paper elevation={0} sx={{ bgcolor: '#F5F3F4', border: '1px solid', borderColor: 'divider', borderLeft: '4px solid #2B6CB0', p: 2, mb: 2 }}>
          <Stack direction="row" spacing={1} sx={{ alignItems: 'center', mb: 1 }}>
            <TimerOutlinedIcon color="primary" />
            <Typography color="#0D1B2A" variant="subtitle2" sx={{ fontWeight: 700 }}>Sau khi tour hoàn thành</Typography>
          </Stack>
          <Typography component="ul" sx={{ pl: 2, mb: '0 !important' }} variant="body2">
            <li>Dữ liệu khuôn mặt (đặc trưng và ảnh đăng ký): xóa cứng khoảng <strong>24 giờ</strong>.</li>
            <li>Ảnh/video tour, dữ liệu định vị, bản ghi phát sóng: xóa cứng khoảng <strong>30 ngày</strong> (ảnh/video gắn sự cố được loại trừ).</li>
            <li>Thông tin cá nhân trên danh sách học sinh: <strong>khử nhận dạng</strong> khi đến hạn (mặc định khoảng ngày tour + 30 ngày) — che tên và thông tin nhận dạng, giữ bản ghi vận hành đã làm mờ.</li>
            <li>Hồ sơ sự cố và nhật ký kiểm toán: giữ lâu hơn theo nghĩa vụ pháp lý hoặc kiểm toán.</li>
          </Typography>
        </Paper>
        <Typography component="p">
          Phụ huynh liên kết với học sinh <strong>theo từng chuyến tour</strong>. Khi tour kết thúc hoặc liên kết hết hạn, quyền xem dữ liệu chuyến chấm dứt theo cửa sổ hệ thống. Hủy tài khoản phụ huynh không tự động xóa danh sách học sinh thuộc quản lý nhà trường.
        </Typography>
      </Section>

      <Section id="privacy-rights" title="8. Quyền của người dùng">
        <Typography component="p">
          Bạn (hoặc phụ huynh, người giám hộ hợp pháp của trẻ) có quyền được biết mục đích xử lý; đồng ý hoặc rút đồng ý theo từng phạm vi; truy cập và yêu cầu chỉnh sửa; yêu cầu hạn chế xử lý; yêu cầu xóa hoặc khử nhận dạng trong phạm vi luật cho phép. Đơn vị vận hành có thể từ chối một phần nếu dữ liệu phải lưu vì hồ sơ sự cố, kiểm toán hoặc nghĩa vụ pháp lý.
        </Typography>
        <Typography component="p">
          Mục tiêu thời hạn xử lý yêu cầu: xác nhận không quá 2 ngày làm việc; rút đồng ý hoặc hạn chế không quá 12 ngày; truy cập hoặc sửa không quá 8 ngày; xóa hoặc khử nhận dạng không quá 18 ngày (có thể kéo dài khi liên quan bên thứ ba, theo quy định pháp luật).
        </Typography>
      </Section>

      <Section id="privacy-share" title="9. Chia sẻ dữ liệu">
        <Typography component="p">
          Dữ liệu chỉ chia sẻ với nhà trường và nhân sự được phân công, đơn vị tổ chức hoặc hướng dẫn viên hiện trường, phụ huynh đúng liên kết chuyến, và nhà cung cấp hạ tầng kỹ thuật (lưu trữ, bản đồ, nhận diện khuôn mặt, thông báo) theo hợp đồng. Mọi bên nhận phải cam kết không dùng lại ngoài mục đích thỏa thuận. Truy cập được giới hạn theo vai trò (ví dụ đại diện trường chỉ xem tour của trường mình).
        </Typography>
      </Section>

      <Section id="privacy-incident" title="10. Sự cố mất mát hoặc lộ dữ liệu">
        <Typography component="p">
          Khi phát hiện dấu hiệu lộ lọt dữ liệu cá nhân (đặc biệt sinh trắc học hoặc vị trí), đơn vị vận hành kích hoạt quy trình nội bộ trong vòng 2 giờ và thông báo cơ quan có thẩm quyền cùng chủ thể bị ảnh hưởng trong vòng 72 giờ sau khi xác nhận sự cố, kèm biện pháp khắc phục — theo Nghị định số 356/2025/NĐ-CP.
        </Typography>
      </Section>

      <Section id="privacy-cookies" title="11. Cookie">
        <Typography component="p">
          Cổng web sử dụng dữ liệu phiên cần thiết để duy trì trạng thái đăng nhập và bảo vệ tài khoản. Cookie không thiết yếu, nếu được áp dụng, sẽ có cơ chế thông báo và lựa chọn phù hợp.
        </Typography>
      </Section>

      <Section id="privacy-contact" title="12. Liên hệ bộ phận bảo vệ dữ liệu">
        <Paper elevation={0} sx={{ bgcolor: '#F0EDEE', p: 2 }}>
          <Stack direction="row" spacing={2} sx={{ alignItems: 'center' }}>
            <SupportAgentOutlinedIcon color="primary" sx={{ fontSize: 36 }} />
            <Box>
              <Typography color="#0D1B2A" sx={{ fontWeight: 700 }}>Đầu mối bảo vệ dữ liệu cá nhân</Typography>
              <Typography color="text.secondary" variant="body2">
                privacy@ventourkids.vn — dùng để gửi yêu cầu truy cập, chỉnh sửa, rút đồng ý hoặc xóa/khử nhận dạng. Thông tin liên hệ chính thức sẽ được xác nhận trước phát hành thương mại.
              </Typography>
            </Box>
          </Stack>
        </Paper>
      </Section>
    </PublicLegalLayout>
  )
}

export default PrivacyPolicyPage
