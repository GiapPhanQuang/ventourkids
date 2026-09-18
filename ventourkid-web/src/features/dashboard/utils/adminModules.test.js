import { describe, expect, test } from 'vitest'

import { PERMISSIONS } from '../../auth/accessControl'
import {
  ADMIN_CORE_MODULES,
  PENDING_SCHOOL_STATUS,
  schoolStatusLabel,
  visibleAdminModules,
} from './adminModules'

describe('visibleAdminModules', () => {
  test('chỉ trả module mà user có quyền', () => {
    const user = { permissions: [PERMISSIONS.SCHOOL_MANAGE, PERMISSIONS.AUDIT_LOG_VIEW] }
    expect(visibleAdminModules(user).map((module) => module.key)).toEqual(['schools', 'audit'])
  })

  test('user không có quyền nào thì không render module rỗng', () => {
    expect(visibleAdminModules({ permissions: [] })).toEqual([])
    expect(visibleAdminModules(undefined)).toEqual([])
  })

  test('quyền wildcard * mở tất cả module', () => {
    expect(visibleAdminModules({ permissions: ['*'] })).toHaveLength(ADMIN_CORE_MODULES.length)
  })

  test('mọi module phải có path nội bộ và tối thiểu 1 quyền', () => {
    for (const module of ADMIN_CORE_MODULES) {
      expect(module.path.startsWith('/')).toBe(true)
      expect(module.permissions.length).toBeGreaterThan(0)
    }
  })
})

describe('schoolStatusLabel', () => {
  test('dịch trạng thái trường và fallback an toàn', () => {
    expect(schoolStatusLabel(PENDING_SCHOOL_STATUS)).toBe('Chờ xác minh')
    expect(schoolStatusLabel('ACTIVE')).toBe('Đang hoạt động')
    expect(schoolStatusLabel('SOMETHING_ELSE')).toBe('SOMETHING_ELSE')
    expect(schoolStatusLabel(null)).toBe('—')
  })
})