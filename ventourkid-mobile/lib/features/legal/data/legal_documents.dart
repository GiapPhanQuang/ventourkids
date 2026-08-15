import '../domain/legal_document.dart';

/// Nội dung bám VK-PDP-001 (Chính sách bảo vệ dữ liệu cá nhân VentourKids).
const privacyPolicyDocument = LegalDocument(
  title: 'Chính sách bảo vệ dữ liệu cá nhân',
  summary:
      'VentourKids minh bạch cách thu thập, sử dụng, lưu trữ và bảo vệ dữ liệu cá nhân '
      '(gồm dữ liệu trẻ em) khi tổ chức, giám sát và vận hành tour học đường, '
      'bám Luật số 91/2025/QH15 và Nghị định số 356/2025/NĐ-CP.',
  sections: [
    LegalSection(
      title: '1. Phạm vi áp dụng',
      body:
          'Chính sách này áp dụng khi bạn sử dụng VentourKids (cổng web, dịch vụ máy chủ, '
          'ứng dụng hiện trường và thiết bị theo dõi được cấp phép), bao gồm phụ huynh hoặc '
          'người giám hộ, học sinh, nhân sự nhà trường, hướng dẫn viên và đội ngũ vận hành tour.\n\n'
          'VentourKids xử lý dữ liệu để phục vụ tour trải nghiệm học đường theo thỏa thuận với '
          'nhà trường hoặc đơn vị tổ chức.',
    ),
    LegalSection(
      title: '2. Dữ liệu thu thập',
      body:
          'Hệ thống có thể xử lý: thông tin tài khoản; danh sách học sinh do trường cung cấp '
          '(họ tên, ngày sinh, lớp, mã học sinh); thông tin liên hệ phụ huynh trên danh sách; '
          'ghi chú y tế khẩn cấp; ảnh đăng ký khuôn mặt và đặc trưng khuôn mặt (khi có đồng ý); '
          'vị trí xe đoàn và thiết bị theo dõi cá nhân (nếu được gán); ảnh/video tour; phát sóng '
          'nội bộ; điểm danh; sự cố; nhật ký kiểm toán.',
    ),
    LegalSection(
      title: '3. Mục đích xử lý',
      body:
          'Dữ liệu chỉ dùng để: cung cấp dịch vụ đặt chỗ, danh sách học sinh, kế hoạch và điểm danh; '
          'bảo đảm an toàn (theo dõi đoàn/xe, hỗ trợ điểm danh, ảnh/video và phát sóng giám sát, '
          'xử lý sự cố y tế); liên lạc và thông báo trong phạm vi phân quyền; tuân thủ pháp luật '
          'và kiểm toán; thống kê đã khử nhận dạng.\n\n'
          'VentourKids không bán dữ liệu cá nhân và không dùng dữ liệu trẻ em để quảng cáo cho bên thứ ba.',
    ),
    LegalSection(
      title: '4. Đồng ý theo mục đích',
      body:
          'Các phạm vi nhạy cảm được tách riêng. Im lặng không được coi là đồng ý. '
          'Bạn có thể rút đồng ý bất kỳ lúc nào; hệ thống sẽ ngừng xử lý mới và xóa hoặc ẩn '
          'dữ liệu dẫn xuất trong phạm vi kỹ thuật cho phép.\n\n'
          '• Khuôn mặt — đăng ký khuôn mặt và hỗ trợ điểm danh\n'
          '• Ảnh và video — xuất hiện hoặc gắn nhận diện trên ảnh, video tour\n'
          '• Phát sóng trực tiếp — xuất hiện trên phát sóng nội bộ phục vụ giám sát\n'
          '• Thiết bị theo dõi cá nhân — gán thiết bị cho học sinh được chọn lọc',
    ),
    LegalSection(
      title: '5. Đồng ý đối với trẻ em',
      body:
          'Dưới 7 tuổi: đồng ý của cha mẹ hoặc người giám hộ. Từ 7 đến dưới 16 tuổi: cần đồng ý '
          'của người học và cha mẹ hoặc người giám hộ khi thu thập trực tiếp từ người học. '
          'Từ 16 tuổi: người học tự quyết định (tour do trường tổ chức vẫn có thể yêu cầu xác nhận '
          'phụ huynh cho ủy quyền tham gia).\n\n'
          'Với tour tiểu học và trung học cơ sở, ủy quyền hoặc đồng ý của phụ huynh là điều kiện '
          'mặc định trước khi bật khuôn mặt, ảnh/video, phát sóng trực tiếp hoặc thiết bị theo dõi cá nhân.',
    ),
    LegalSection(
      title: '6. Trí tuệ nhân tạo và sinh trắc học',
      body:
          'Thuật toán nhận diện khuôn mặt được dùng để hỗ trợ điểm danh và/hoặc gắn ảnh, video '
          'với học sinh đã đăng ký khuôn mặt. Kết quả thuật toán không thay thế điểm danh hoặc '
          'đếm sĩ số thủ công của nhân sự hiện trường. Phụ huynh có thể từ chối hoặc rút đồng ý '
          'khuôn mặt hoặc ảnh/video bất kỳ lúc nào.',
    ),
    LegalSection(
      title: '7. Lưu trữ, xóa và khử nhận dạng',
      body:
          'Sau khi tour hoàn thành:\n'
          '• Dữ liệu khuôn mặt: xóa cứng khoảng 24 giờ.\n'
          '• Ảnh/video tour, dữ liệu định vị, bản ghi phát sóng: xóa cứng khoảng 30 ngày '
          '(ảnh/video gắn sự cố được loại trừ).\n'
          '• Thông tin cá nhân trên danh sách học sinh: khử nhận dạng khi đến hạn '
          '(mặc định khoảng ngày tour + 30 ngày).\n'
          '• Hồ sơ sự cố và nhật ký kiểm toán: giữ lâu hơn theo nghĩa vụ pháp lý hoặc kiểm toán.\n\n'
          'Phụ huynh liên kết với học sinh theo từng chuyến tour. Khi tour kết thúc hoặc liên kết '
          'hết hạn, quyền xem dữ liệu chuyến chấm dứt theo cửa sổ hệ thống.',
    ),
    LegalSection(
      title: '8. Quyền của người dùng',
      body:
          'Bạn (hoặc phụ huynh, người giám hộ hợp pháp của trẻ) có quyền: biết mục đích xử lý; '
          'đồng ý hoặc rút đồng ý theo từng phạm vi; truy cập và yêu cầu chỉnh sửa; yêu cầu hạn chế '
          'xử lý; yêu cầu xóa hoặc khử nhận dạng trong phạm vi luật cho phép.\n\n'
          'Mục tiêu thời hạn xử lý yêu cầu: xác nhận không quá 2 ngày làm việc; rút đồng ý hoặc '
          'hạn chế không quá 12 ngày; truy cập hoặc sửa không quá 8 ngày; xóa hoặc khử nhận dạng '
          'không quá 18 ngày (có thể kéo dài khi liên quan bên thứ ba).',
    ),
    LegalSection(
      title: '9. Chia sẻ dữ liệu',
      body:
          'Dữ liệu chỉ chia sẻ với nhà trường và nhân sự được phân công, đơn vị tổ chức hoặc '
          'hướng dẫn viên hiện trường, phụ huynh đúng liên kết chuyến, và nhà cung cấp hạ tầng '
          'kỹ thuật theo hợp đồng. Truy cập được giới hạn theo vai trò.',
    ),
    LegalSection(
      title: '10. Sự cố mất mát hoặc lộ dữ liệu',
      body:
          'Khi phát hiện dấu hiệu lộ lọt dữ liệu cá nhân (đặc biệt sinh trắc học hoặc vị trí), '
          'đơn vị vận hành kích hoạt quy trình nội bộ trong vòng 2 giờ và thông báo cơ quan có '
          'thẩm quyền cùng chủ thể bị ảnh hưởng trong vòng 72 giờ sau khi xác nhận sự cố — '
          'theo Nghị định số 356/2025/NĐ-CP.',
    ),
    LegalSection(
      title: '11. Cookie và dữ liệu phiên',
      body:
          'Ứng dụng và cổng web sử dụng dữ liệu phiên cần thiết để duy trì trạng thái đăng nhập '
          'và bảo vệ tài khoản. Cookie không thiết yếu, nếu được áp dụng, sẽ có thông báo và lựa chọn phù hợp.',
    ),
    LegalSection(
      title: '12. Liên hệ',
      body:
          'Đầu mối bảo vệ dữ liệu cá nhân: privacy@ventourkids.vn\n\n'
          'Dùng để gửi yêu cầu truy cập, chỉnh sửa, rút đồng ý hoặc xóa/khử nhận dạng. '
          'Thông tin liên hệ chính thức sẽ được xác nhận trước phát hành thương mại.\n\n'
          'Mã tài liệu nội bộ: VK-PDP-001 — phiên bản 1.0 (15/08/2026).',
    ),
  ],
);

const termsOfServiceDocument = LegalDocument(
  title: 'Điều khoản sử dụng',
  summary:
      'Các điều khoản này quy định cách sử dụng cổng web, ứng dụng và những tính năng '
      'hỗ trợ vận hành tour của VentourKids.',
  sections: [
    LegalSection(
      title: '1. Chấp nhận điều khoản',
      body:
          'Bằng việc tạo tài khoản hoặc sử dụng nền tảng VentourKids, bạn đồng ý tuân thủ '
          'các Điều khoản sử dụng này. Nếu không đồng ý với bất kỳ nội dung nào, vui lòng '
          'ngừng sử dụng dịch vụ và liên hệ đơn vị quản lý tài khoản để được hỗ trợ.',
    ),
    LegalSection(
      title: '2. Phạm vi dịch vụ',
      body:
          'VentourKids cung cấp công cụ hỗ trợ quản lý học sinh trong các chuyến tham quan, '
          'bao gồm yêu cầu/đặt tour, danh sách học sinh và hồ sơ, điểm danh (khuôn mặt khi có '
          'đồng thuận), định vị xe, thông báo sự cố, ảnh/video và phát sóng nội bộ, báo cáo vận hành. '
          'Nền tảng là hệ thống hỗ trợ và không cam kết loại bỏ hoàn toàn mọi rủi ro trong thực tế.',
    ),
    LegalSection(
      title: '3. Tài khoản người dùng',
      body:
          'Người dùng phải cung cấp thông tin chính xác, bảo vệ thông tin đăng nhập và chỉ thao tác '
          'trong vai trò/quyền được cấp. Nghiêm cấm chia sẻ tài khoản, mạo danh, vượt quyền, '
          'truy cập trái phép dữ liệu trẻ em hoặc sử dụng dữ liệu theo dõi và ảnh/video ngoài '
          'mục đích được phê duyệt.',
    ),
    LegalSection(
      title: '4. Miễn trừ trách nhiệm và giới hạn',
      body:
          'VentourKids được cung cấp như một nền tảng hỗ trợ vận hành. Khả năng hoạt động có thể '
          'bị ảnh hưởng bởi kết nối mạng, thiết bị, dịch vụ bên thứ ba hoặc sự kiện ngoài phạm vi '
          'kiểm soát hợp lý. Nội dung giới hạn trách nhiệm chính thức phải được bộ phận pháp lý '
          'xác nhận và không loại trừ các quyền không thể bị loại trừ theo quy định áp dụng.\n\n'
          'VentourKids hỗ trợ quản lý an toàn, không thay thế sự giám sát trực tiếp của người lớn hiện trường.',
    ),
  ],
);
