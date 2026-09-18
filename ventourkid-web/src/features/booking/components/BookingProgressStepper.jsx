import {
  AlertCircle,
  Bus,
  CheckCircle2,
  FileCheck,
  FileSignature,
  FileText,
  Flag,
  Users,
} from 'lucide-react'

const STEP_DEFINITIONS = [
  {
    id: 'request',
    title: 'Yêu cầu tour',
    shortTitle: 'Yêu cầu',
    icon: FileText,
    statuses: ['DRAFT', 'PENDING', 'IN_CONSULTATION'],
  },
  {
    id: 'proposal',
    title: 'Báo giá & Đề xuất',
    shortTitle: 'Báo giá',
    icon: FileCheck,
    statuses: ['PROPOSAL_SENT'],
  },
  {
    id: 'contract',
    title: 'Chấp nhận & Hợp đồng',
    shortTitle: 'Hợp đồng',
    icon: FileSignature,
    statuses: ['ACCEPTED', 'CONTRACT_UPLOADED', 'CONTRACT_APPROVED'],
  },
  {
    id: 'roster',
    title: 'Sĩ số & Phụ huynh',
    shortTitle: 'Sĩ số',
    icon: Users,
    statuses: ['CONFIRMED'],
  },
  {
    id: 'ready',
    title: 'Sẵn sàng khởi hành',
    shortTitle: 'Khởi hành',
    icon: Flag,
    // COMPLETED is handled separately so every step shows as done (not "still departing").
    statuses: ['ONGOING'],
  },
]

function getStepIndex(status) {
  if (status === 'CANCELLED') return -1
  // Past the last step → all circles render as completed checkmarks.
  if (status === 'COMPLETED') return STEP_DEFINITIONS.length
  const index = STEP_DEFINITIONS.findIndex((step) => step.statuses.includes(status))
  return index !== -1 ? index : 0
}

function getGuidanceMessage(status, isSchoolView, isOffline) {
  if (status === 'CANCELLED') {
    return {
      type: 'danger',
      title: 'Booking đã bị hủy',
      text: 'Yêu cầu tham quan này đã ngưng xử lý. Vui lòng xem thông tin chi tiết trong nhật ký lịch sử.',
    }
  }

  if (isOffline) {
    if (status === 'PROPOSAL_SENT') {
      return {
        type: 'info',
        title: 'Sales quản lý (OFFLINE)',
        text: isSchoolView
          ? 'Đề xuất đang được trao đổi trực tiếp qua điện thoại / hợp đồng ký.'
          : 'Đã gửi báo giá. Nếu nhà trường đồng ý, tiến hành tạo và upload hợp đồng đã ký.',
      }
    }
  }

  switch (status) {
    case 'DRAFT':
    case 'PENDING':
    case 'IN_CONSULTATION':
      return {
        type: 'info',
        title: 'Bước 1: Tiếp nhận & Tư vấn',
        text: isSchoolView
          ? status === 'IN_CONSULTATION'
            ? 'Nhân viên kinh doanh đã nhận yêu cầu và đang tư vấn. Bạn sẽ nhận đề xuất khi sẵn sàng.'
            : 'Yêu cầu tour đã gửi thành công. Hệ thống đang phân công nhân viên kinh doanh phụ trách.'
          : status === 'IN_CONSULTATION'
            ? 'Bạn đang phụ trách booking này. Tiếp tục tư vấn và soạn đề xuất cho nhà trường.'
            : 'Yêu cầu mới từ nhà trường. Nhận booking để tư vấn và soạn thảo phương án báo giá.',
      }

    case 'PROPOSAL_SENT':
      return {
        type: 'warning',
        title: 'Bước 2: Phản hồi Báo giá',
        text: isSchoolView
          ? 'Sales đã gửi Đề xuất & Báo giá. Vui lòng vào tab "Đề xuất" để duyệt hoặc yêu cầu chỉnh sửa.'
          : 'Đã gửi Đề xuất & Báo giá. Đang chờ đại diện nhà trường xem và gửi phản hồi.',
      }

    case 'ACCEPTED':
    case 'CONTRACT_UPLOADED':
    case 'CONTRACT_APPROVED':
      return {
        type: 'warning',
        title: 'Bước 3: Ký kết Hợp đồng',
        text: isSchoolView
          ? 'Bạn đã chấp nhận đề xuất! Đang chờ Sales upload và hoàn tất thủ tục hợp đồng.'
          : 'Nhà trường đã chấp nhận đề xuất! Upload bản hợp đồng đã ký để xác nhận chuyến tham quan.',
      }

    case 'CONFIRMED':
      return {
        type: 'success',
        title: 'Bước 4: Chuẩn bị Sĩ số & Phụ huynh',
        text: isSchoolView
          ? 'Chuyến tham quan đã xác nhận! Vui lòng kiểm tra sĩ số học sinh và gửi xác nhận cho phụ huynh.'
          : 'Chuyến tham quan đã xác nhận! Đội Ops đang lập kế hoạch vận hành và phân công tài nguyên.',
      }

    case 'ONGOING':
      return {
        type: 'success',
        title: 'Bước 5: Vận hành chuyến đi',
        text: 'Kế hoạch vận hành đã sẵn sàng. Chuyến tham quan đang diễn ra hoặc sắp khởi hành.',
      }

    case 'COMPLETED':
      return {
        type: 'success',
        title: 'Chuyến tham quan đã hoàn thành',
        text: isSchoolView
          ? 'Toàn bộ tiến trình booking đã kết thúc. Bạn có thể xem lại kế hoạch, bảo hiểm và gửi đánh giá sau tour.'
          : 'Chuyến tham quan đã kết thúc. Có thể xem lại hồ sơ vận hành và phản hồi sau tour nếu có.',
      }

    default:
      return {
        type: 'info',
        title: 'Trạng thái booking',
        text: 'Theo dõi tiến trình xử lý chuyến tham quan bên dưới.',
      }
  }
}

export default function BookingProgressStepper({ status, isSchoolView = false, isOffline = false }) {
  const isCancelled = status === 'CANCELLED'
  const activeIndex = getStepIndex(status)
  const guidance = getGuidanceMessage(status, isSchoolView, isOffline)

  return (
    <div className="mb-6 overflow-hidden rounded-2xl border border-neutral-200 bg-white p-5 shadow-sm">
      {/* Header Label */}
      <div className="mb-4 flex items-center justify-between">
        <p className="text-xs font-bold uppercase tracking-wider text-neutral-400">
          Tiến trình Booking
        </p>
        {isCancelled && (
          <span className="inline-flex items-center gap-1 rounded-full bg-rose-100 px-2.5 py-0.5 text-xs font-semibold text-rose-700">
            <AlertCircle size={13} /> Đã hủy
          </span>
        )}
      </div>

      {/* Stepper Steps Row */}
      <div className="relative flex items-center justify-between">
        {STEP_DEFINITIONS.map((step, index) => {
          const Icon = step.icon
          const isCompleted = !isCancelled && index < activeIndex
          const isActive = !isCancelled && index === activeIndex

          return (
            <div key={step.id} className="relative flex flex-1 flex-col items-center group">
              {/* Connector Line */}
              {index < STEP_DEFINITIONS.length - 1 && (
                <div
                  className={`absolute left-[50%] top-4 -z-0 h-0.5 w-full transition-colors duration-300 ${
                    !isCancelled && index < activeIndex ? 'bg-emerald-500' : 'bg-neutral-200'
                  }`}
                />
              )}

              {/* Circle Icon */}
              <div
                className={`relative z-10 flex h-9 w-9 items-center justify-center rounded-full border-2 transition-all duration-300 ${
                  isCompleted
                    ? 'border-emerald-500 bg-emerald-500 text-white shadow-sm'
                    : isActive
                      ? 'border-blue-600 bg-blue-600 text-white ring-4 ring-blue-100 shadow-md scale-105'
                      : isCancelled
                        ? 'border-neutral-200 bg-neutral-100 text-neutral-400'
                        : 'border-neutral-300 bg-white text-neutral-400'
                }`}
              >
                {isCompleted ? <CheckCircle2 size={18} /> : <Icon size={16} />}
              </div>

              {/* Step Title Label */}
              <div className="mt-2 text-center">
                <p
                  className={`text-xs font-medium transition-colors ${
                    isCompleted
                      ? 'text-emerald-700 font-semibold'
                      : isActive
                        ? 'text-blue-600 font-bold'
                        : 'text-neutral-500'
                  }`}
                >
                  <span className="hidden sm:inline">{step.title}</span>
                  <span className="sm:hidden">{step.shortTitle}</span>
                </p>
              </div>
            </div>
          )
        })}
      </div>

      {/* Role Guidance Callout Banner */}
      <div
        className={`mt-5 flex items-start gap-3 rounded-xl border p-3.5 text-xs transition-all ${
          guidance.type === 'danger'
            ? 'border-rose-200 bg-rose-50/80 text-rose-900'
            : guidance.type === 'warning'
              ? 'border-amber-200 bg-amber-50/80 text-amber-900'
              : guidance.type === 'success'
                ? 'border-emerald-200 bg-emerald-50/80 text-emerald-900'
                : 'border-blue-200 bg-blue-50/80 text-blue-900'
        }`}
      >
        <div className="mt-0.5 shrink-0">
          {guidance.type === 'danger' ? (
            <AlertCircle size={16} className="text-rose-600" />
          ) : guidance.type === 'warning' ? (
            <AlertCircle size={16} className="text-amber-600" />
          ) : guidance.type === 'success' ? (
            <CheckCircle2 size={16} className="text-emerald-600" />
          ) : (
            <Bus size={16} className="text-blue-600" />
          )}
        </div>
        <div>
          <p className="font-bold">{guidance.title}</p>
          <p className="mt-0.5 opacity-90 leading-relaxed">{guidance.text}</p>
        </div>
      </div>
    </div>
  )
}
