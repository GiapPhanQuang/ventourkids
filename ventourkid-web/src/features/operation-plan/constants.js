// Nhãn tiếng Việt cho các enum backend (KTBMS-OPPLAN-EDS-002) — giữ tách khỏi component để dùng
// chung giữa Queue/Workspace/Review.

export const STATUS_LABELS = {
  PENDING_PLANNING: 'Chờ lên kế hoạch',
  PLANNING: 'Đang lên kế hoạch',
  IN_REVIEW: 'Chờ duyệt',
  APPROVED: 'Đã duyệt',
  READY: 'Sẵn sàng',
  IN_PROGRESS: 'Đang diễn ra',
  COMPLETED: 'Hoàn tất',
  CANCELLED: 'Đã huỷ',
}

export const CHECKPOINT_KIND_LABELS = {
  NORMAL: 'Điểm dừng',
  PICKUP: 'Đón học sinh',
  DROPOFF: 'Trả học sinh',
  MEAL: 'Ăn uống',
}

export const PLAN_ITEM_KIND_LABELS = {
  ATTENDANCE: 'Điểm danh',
  VEHICLE_INSPECTION: 'Kiểm tra xe',
  ACTUAL_HEADCOUNT: 'Sĩ số thực tế',
}

export const PREP_TASK_STATUS_LABELS = {
  TODO: 'Cần làm',
  IN_PROGRESS: 'Đang làm',
  DONE: 'Hoàn tất',
  NOT_APPLICABLE: 'Không cần',
}

export const PREP_TASK_CATEGORY_LABELS = {
  MEAL: 'Ăn uống',
  TICKET: 'Vé/Vé vào cổng',
  GIFT: 'Quà tặng',
  STAFF: 'Nhân sự',
  MEDIA: 'Media',
  EXPERIENCE: 'Trải nghiệm',
  OTHER: 'Khác',
}

export const READY_GATE_LABELS = {
  'G11-roster': 'Sĩ số đã xác nhận & danh sách đã chốt',
  'G11-group': 'Học sinh đã xếp xe',
  'G11-vehicle': 'Xe đủ chỗ',
  'G11-guide': 'Xe có hướng dẫn viên',
  'G11-tracker': 'Xe có HDV; vị trí = điện thoại HDV đang cầm, không phải GPS gắn xe',
  'G-COORD': 'Checkpoint có toạ độ',
  'G16-insurance': 'Bảo hiểm (đã tải lên; quản lý tour sẽ duyệt)',
  'G17-meal': 'Dị ứng thực phẩm (MEAL)',
  'G-PREP': 'Việc chuẩn bị quan trọng',
  'G-EXECUTION-ITEMS': 'Hạng mục thực thi (điểm danh)',
  'G-CONSENT': 'Đồng thuận khuôn mặt (PH qua link / hết hạn = từ chối)',
}
