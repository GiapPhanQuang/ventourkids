export type MomentCard = {
  title: string
  description: string
  image: string
  wide?: boolean
  href?: string
}

export type TestimonialCard = {
  name: string
  quote: string
  image: string
  rotate: string
}

/** Fallback imagery when API packages have no covers yet */
export const heroImage =
  'https://images.unsplash.com/photo-1528127269322-539801943592?auto=format&fit=crop&w=2200&q=90'
export const volcanoImage =
  'https://images.unsplash.com/photo-1441974231531-c6227db76b6e?auto=format&fit=crop&w=1400&q=90'
export const mountainImage =
  'https://images.unsplash.com/photo-1506905925346-21bda4d32df4?auto=format&fit=crop&w=1200&q=90'
export const sunriseImage =
  'https://images.unsplash.com/photo-1469474968028-56623f02e42e?auto=format&fit=crop&w=1200&q=90'
export const nightImage =
  'https://images.unsplash.com/photo-1578662996442-48f60103fc96?auto=format&fit=crop&w=1200&q=90'
export const trailImage =
  'https://images.unsplash.com/photo-1502086223501-7ea6ecd79368?auto=format&fit=crop&w=1200&q=90'
export const peopleImage =
  'https://images.unsplash.com/photo-1529156069898-49953e39b3ac?auto=format&fit=crop&w=1200&q=90'
export const jeepImage =
  'https://images.unsplash.com/photo-1578749556568-bc2c40e68b61?auto=format&fit=crop&w=1200&q=90'

export const momentsFallback: MomentCard[] = [
  {
    title: 'Làng cổ Đường Lâm',
    description: 'Học sinh khám phá di sản làng Việt và nghề truyền thống.',
    image: heroImage,
  },
  {
    title: 'Bảo tàng Thiên nhiên',
    description: 'Trải nghiệm STEM qua hiện vật và hoạt động nhóm.',
    image: nightImage,
  },
  {
    title: 'Ba Vì xanh',
    description: 'Hành trình ngoài trời gắn kết lớp và rèn kỹ năng sống.',
    image: volcanoImage,
  },
  {
    title: 'Tràng An – Ninh Bình',
    description: 'Khám phá thắng cảnh và văn hóa địa phương trong 2 ngày 1 đêm.',
    image: mountainImage,
    wide: true,
  },
  {
    title: 'Làng nghề Bát Tràng',
    description: 'Thực hành gốm và tìm hiểu chuỗi giá trị thủ công.',
    image: jeepImage,
  },
  {
    title: 'Côn Sơn – Kiếp Bạc',
    description: 'Hành trình lịch sử gắn với di tích và câu chuyện dân tộc.',
    image: sunriseImage,
  },
]

export const testimonials: TestimonialCard[] = [
  {
    name: 'Cô Minh Anh',
    quote: 'Tour Đường Lâm giúp học sinh hiểu di sản gần gũi hơn sách giáo khoa rất nhiều.',
    image: peopleImage,
    rotate: '-rotate-3',
  },
  {
    name: 'Thầy Quang Huy',
    quote: 'Lịch trình rõ, an toàn, giáo viên hỗ trợ tốt — nhà trường rất yên tâm.',
    image: trailImage,
    rotate: 'rotate-2',
  },
  {
    name: 'Cô Thu Hà',
    quote: 'Bảo tàng Thiên nhiên kích thích các em hỏi và thảo luận rất sôi nổi.',
    image: nightImage,
    rotate: 'rotate-0',
  },
  {
    name: 'Thầy Đức Thành',
    quote: 'Ba Vì gắn kết lớp tốt; quy trình đặt tour qua VentourKids gọn và minh bạch.',
    image: volcanoImage,
    rotate: 'rotate-3',
  },
  {
    name: 'Cô Lan Phương',
    quote: 'Ninh Bình 2N1Đ tổ chức chu đáo — phụ huynh phản hồi rất tích cực.',
    image: mountainImage,
    rotate: '-rotate-2',
  },
]

export const bookingSteps = [
  ['Chọn gói tour', 'Xem danh sách gói đã công bố, lọc theo khối lớp và thời lượng phù hợp nhà trường.'],
  ['Gửi yêu cầu đặt', 'Đại diện trường gửi yêu cầu kèm ngày dự kiến và số lượng học sinh.'],
  ['Nhận xác nhận', 'Đội vận hành VentourKids liên hệ, chốt lịch trình và điều kiện thực hiện.'],
  ['Khởi hành an toàn', 'Học sinh đi tour theo lịch; nhà trường theo dõi thông tin vận hành trên hệ thống.'],
]

export const fadeUp = {
  initial: { opacity: 0, y: 46 },
  whileInView: { opacity: 1, y: 0 },
  viewport: { once: true, amount: 0.22, margin: '-10% 0px -10% 0px' },
  transition: { duration: 0.95, ease: [0.16, 1, 0.3, 1] },
}
