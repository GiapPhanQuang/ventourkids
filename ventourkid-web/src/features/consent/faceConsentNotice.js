/** Canonical parent-facing face-consent copy (Luật 91/2025/QH15, NĐ 356/2025/NĐ-CP). */

export const FACE_CONSENT_NOTICE = {
  legalBasis:
    'Căn cứ Luật Bảo vệ dữ liệu cá nhân số 91/2025/QH15 và Nghị định số 356/2025/NĐ-CP của Chính phủ quy định chi tiết một số điều và biện pháp thi hành Luật Bảo vệ dữ liệu cá nhân, VentourKids cần sự đồng ý của cha, mẹ hoặc người giám hộ hợp pháp trước khi thu thập và xử lý dữ liệu nhận diện khuôn mặt của trẻ.',
  sections: [
    {
      title: '1. Loại dữ liệu thu thập',
      paragraphs: [
        'Chúng tôi thu thập hình ảnh khuôn mặt và các đặc điểm sinh trắc học liên quan đến khuôn mặt của trẻ (thuộc nhóm dữ liệu cá nhân nhạy cảm theo quy định pháp luật). Dữ liệu nhận diện được lưu dưới dạng đặc trưng đã mã hóa (embedding); ảnh gốc không phải dữ liệu nhận diện chính.',
      ],
    },
    {
      title: '2. Mục đích xử lý dữ liệu',
      paragraphs: [
        'Dữ liệu khuôn mặt của trẻ chỉ được sử dụng cho các mục đích cụ thể sau trong chuyến tham quan do nhà trường tổ chức trên VentourKids:',
      ],
      bullets: [
        'Đăng ký khuôn mặt trước chuyến đi để hệ thống nhận diện được trẻ.',
        'Hỗ trợ điểm danh tự động tại các điểm kiểm tra trong chuyến đi (lên xe, địa điểm hoạt động, kết thúc ngày).',
        'Hỗ trợ nhân sự hiện trường xác nhận trẻ có mặt, nhằm bảo đảm an toàn trong suốt chuyến đi.',
      ],
      after:
        'Nếu từ chối hoặc rút đồng ý, giáo viên/hướng dẫn viên điểm danh thủ công; hệ thống không thu thập hay so khớp khuôn mặt của trẻ.',
    },
    {
      title: '3. Phương thức xử lý và biện pháp bảo vệ dữ liệu',
      bullets: [
        'Dữ liệu được mã hóa và giới hạn truy cập theo vai trò (phụ huynh liên kết, nhà trường, hướng dẫn viên/giáo viên được phân công, đội vận hành).',
        'Chúng tôi không bán dữ liệu khuôn mặt và không dùng dữ liệu này cho quảng cáo công khai.',
        'Không chuyển giao dữ liệu khuôn mặt cho bên thứ ba ngoài phạm vi vận hành chuyến đi (nhà trường, nhân sự được phân công, nhà cung cấp hạ tầng kỹ thuật theo hợp đồng), trừ khi có đồng ý bằng văn bản của phụ huynh hoặc theo quy định của pháp luật.',
      ],
    },
    {
      title: '4. Thời gian lưu trữ dữ liệu',
      bullets: [
        'Trong thời gian trẻ tham gia chuyến đi, từ khi đăng ký khuôn mặt đến khi tour hoàn thành.',
        'Sau khi tour hoàn thành: xóa cứng dữ liệu khuôn mặt (ảnh đăng ký và đặc trưng) theo chính sách lưu trữ, mặc định khoảng 24 giờ.',
        'Phụ huynh có thể yêu cầu xóa sớm hơn bất kỳ lúc nào; hệ thống sẽ ngừng xử lý mới và xóa dữ liệu khuôn mặt trong phạm vi kỹ thuật và pháp luật cho phép.',
      ],
    },
    {
      title: '5. Quyền của cha, mẹ hoặc người giám hộ hợp pháp',
      paragraphs: [
        'Quý phụ huynh có đầy đủ các quyền cốt lõi theo Luật Bảo vệ dữ liệu cá nhân 2025, bao gồm:',
      ],
      bullets: [
        'Quyền được biết, quyền đồng ý, quyền truy cập, chỉnh sửa hoặc yêu cầu cung cấp dữ liệu của trẻ.',
        'Quyền rút lại sự đồng thuận và yêu cầu hạn chế xử lý dữ liệu bất kỳ lúc nào. Việc rút đồng ý không làm mất hiệu lực các xử lý đã thực hiện hợp pháp trước thời điểm rút.',
        'Quyền yêu cầu xóa dữ liệu khuôn mặt của trẻ khỏi hệ thống.',
      ],
      after:
        'Độ tuổi đồng ý: dưới 7 tuổi chỉ cần đồng ý của cha mẹ hoặc người giám hộ; từ đủ 7 tuổi đến dưới 16 tuổi cần cả đồng ý của trẻ và của phụ huynh; từ đủ 16 tuổi người học tự quyết định (tour do trường tổ chức vẫn yêu cầu xác nhận phụ huynh).',
    },
  ],
  attestations: [
    {
      id: 'guardian',
      label: 'Tôi là cha, mẹ hoặc người giám hộ hợp pháp của trẻ.',
    },
    {
      id: 'read',
      label: 'Tôi đã đọc, hiểu rõ và đồng ý toàn bộ các điều khoản nêu trên về dữ liệu khuôn mặt.',
    },
    {
      id: 'child',
      label: 'Nếu trẻ từ đủ 7 tuổi đến dưới 16 tuổi: tôi đã giải thích và nhận được sự đồng ý của trẻ về việc xử lý dữ liệu khuôn mặt này.',
    },
  ],
}

export function formatFaceConsentNotice(notice = FACE_CONSENT_NOTICE) {
  const parts = [notice.legalBasis, '']
  for (const section of notice.sections) {
    parts.push(section.title)
    for (const paragraph of section.paragraphs || []) parts.push(paragraph)
    for (const bullet of section.bullets || []) parts.push(`• ${bullet}`)
    if (section.after) parts.push(section.after)
    parts.push('')
  }
  return parts.join('\n').trim()
}

export const DEFAULT_FACE_ATTENDANCE_DESCRIPTION = formatFaceConsentNotice()

export const DEFAULT_MANDATORY_TOUR_TERMS =
  'Tham gia chuyến đi đồng nghĩa với việc chấp nhận xử lý các dữ liệu vận hành bắt buộc sau:\n'
  + '1) Định vị GPS từ điện thoại hướng dẫn viên đang cầm máy. Đây không phải vị trí xe hay từng học sinh; tín hiệu có thể mất khi hết pin, mất mạng, hoặc HDV rời xe.\n'
  + '2) Chụp, lưu ảnh và video nội bộ phục vụ phụ huynh, nhà trường và đội vận hành — không dùng cho quảng cáo công khai.\n'
  + 'Đây là điều kiện tham gia dịch vụ, không phải lựa chọn riêng.'

export const DEFAULT_CONSENT_NOTICE_TEXT =
  'Căn cứ Luật Bảo vệ dữ liệu cá nhân số 91/2025/QH15 và Nghị định số 356/2025/NĐ-CP, vui lòng xác nhận điều khoản vận hành bắt buộc của chuyến đi và lựa chọn đồng ý (hoặc từ chối) xử lý dữ liệu khuôn mặt của trẻ.'

export const DEFAULT_SCOPE_DESCRIPTIONS = {
  FACE_ATTENDANCE: DEFAULT_FACE_ATTENDANCE_DESCRIPTION,
}

export function shouldRenderStructuredFaceNotice(snapshotText) {
  if (!snapshotText) return true
  return snapshotText.includes('91/2025/QH15')
}
