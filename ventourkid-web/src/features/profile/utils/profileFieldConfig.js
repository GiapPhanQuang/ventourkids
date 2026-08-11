import { USER_ROLES } from '../../auth/accessControl'

const INTERNAL_STAFF_ROLES = new Set([
  USER_ROLES.SALES_STAFF,
  USER_ROLES.TOUR_MANAGER,
  USER_ROLES.TOUR_OPERATOR_STAFF,
  USER_ROLES.ADMIN,
  USER_ROLES.TEACHER,
  USER_ROLES.TOUR_GUIDE,
])

export function getProfileFieldConfig(role) {
  if (role === USER_ROLES.PARENT) {
    return {
      fullName: { editable: true, label: 'Họ và tên phụ huynh', required: true },
      email: { editable: true, label: 'Địa chỉ email' },
      phoneNumber: {
        editable: false,
        label: 'Số điện thoại phụ huynh',
        helperText:
          'SĐT phụ huynh được lấy từ danh sách học sinh. Nếu cần thay đổi, liên hệ nhà trường/điều phối tour.',
      },
      showSchoolInfo: false,
      formSubtitle: 'Cập nhật thông tin liên hệ để hệ thống đối chiếu với danh sách học sinh.',
      includePhoneInPayload: false,
    }
  }

  if (role === USER_ROLES.SCHOOL_REPRESENTATIVE) {
    return {
      fullName: { editable: true, label: 'Họ và tên', required: true },
      email: { editable: false, label: 'Địa chỉ email' },
      phoneNumber: { editable: true, label: 'Số điện thoại liên hệ' },
      showSchoolInfo: true,
      formSubtitle: 'Cập nhật thông tin liên hệ cá nhân. Thông tin nhà trường do hệ thống quản lý.',
      includePhoneInPayload: true,
    }
  }

  if (INTERNAL_STAFF_ROLES.has(role)) {
    return {
      fullName: { editable: true, label: 'Họ và tên', required: true },
      email: { editable: false, label: 'Địa chỉ email' },
      phoneNumber: { editable: true, label: 'Số điện thoại' },
      showSchoolInfo: false,
      formSubtitle: 'Cập nhật thông tin liên hệ tài khoản nội bộ VentourKids.',
      includePhoneInPayload: true,
    }
  }

  return {
    fullName: { editable: true, label: 'Họ và tên', required: true },
    email: { editable: false, label: 'Địa chỉ email' },
    phoneNumber: { editable: true, label: 'Số điện thoại' },
    showSchoolInfo: false,
    formSubtitle: 'Cập nhật thông tin tài khoản.',
    includePhoneInPayload: true,
  }
}
