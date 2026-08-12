import { useCallback, useEffect, useMemo, useState } from 'react'
import {
  AlertTriangle,
  Check,
  ChevronDown,
  ChevronRight,
  Lock,
  Search,
  Shield,
  ShieldCheck,
  Users,
} from 'lucide-react'
import { toast } from 'sonner'

import { getPermissions, getRoles, updateRolePermissions } from '../api/adminManagementApi'
import AppLoading from '../../../shared/components/AppLoading'
import Button from '../../../shared/components/ui/Button'
import Card from '../../../shared/components/ui/Card'
import PageHeader from '../../../shared/components/ui/PageHeader'

const ACTION_SUFFIXES = new Set([
  'VIEW', 'MANAGE', 'APPROVE', 'CREATE', 'MODERATE', 'UPLOAD', 'ASSIGN',
  'REPLACE', 'READ', 'UPDATE', 'REQUEST', 'CONFIRM', 'REVIEW', 'OPERATE',
])

const GROUP_LABELS = {
  PROFILE: 'Hồ sơ cá nhân',
  DATA_ANONYMIZATION: 'Ẩn danh dữ liệu',
  ACCOUNT: 'Tài khoản',
  DASHBOARD_ADMIN: 'Dashboard Admin',
  DASHBOARD_SCHOOL: 'Dashboard Trường',
  DASHBOARD_STAFF: 'Dashboard Nhân viên',
  SCHOOL: 'Trường học',
  USER: 'Người dùng',
  ROLE: 'Vai trò & quyền',
  APPROVAL: 'Phê duyệt',
  AUDIT_LOG: 'Nhật ký audit',
  TOUR: 'Tour',
  TRACKING: 'Theo dõi GPS',
  GPS_DEVICE: 'Thiết bị GPS',
  TOUR_REQUEST: 'Yêu cầu tour',
  BOOKING: 'Booking',
  CONTRACT: 'Hợp đồng',
  ROSTER: 'Danh sách học sinh',
  DOCUMENT: 'Tài liệu',
  TEACHER: 'Giáo viên',
  MESSAGE: 'Tin nhắn',
  LIVESTREAM: 'Livestream',
  SESSION: 'Phiên đăng nhập',
  SYSTEM_POLICY: 'Chính sách hệ thống',
  DATA_RETENTION: 'Lưu trữ dữ liệu',
  MEDIA: 'Media',
  ACTIVITY: 'Hoạt động trải nghiệm',
  DESTINATION: 'Điểm đến',
  TOURPACKAGE: 'Gói tour',
  TOURGUIDE: 'Hướng dẫn viên',
  TRANSPORT_PROVIDER: 'Nhà cung cấp vận chuyển',
  VEHICLE: 'Phương tiện',
  TRACKER: 'Thiết bị tracker',
  OPERATIONPLAN: 'Kế hoạch vận hành',
  ATTENDANCE: 'Điểm danh',
  AI_CHATBOT: 'AI Chatbot',
  INCIDENT: 'Sự cố',
  BLOG: 'Blog',
}

const ROLE_ACCENTS = [
  { dot: 'bg-violet-500', border: 'border-l-violet-500', ring: 'ring-violet-200', bg: 'bg-violet-50', text: 'text-violet-700' },
  { dot: 'bg-sky-500', border: 'border-l-sky-500', ring: 'ring-sky-200', bg: 'bg-sky-50', text: 'text-sky-700' },
  { dot: 'bg-emerald-500', border: 'border-l-emerald-500', ring: 'ring-emerald-200', bg: 'bg-emerald-50', text: 'text-emerald-700' },
  { dot: 'bg-amber-500', border: 'border-l-amber-500', ring: 'ring-amber-200', bg: 'bg-amber-50', text: 'text-amber-700' },
  { dot: 'bg-rose-500', border: 'border-l-rose-500', ring: 'ring-rose-200', bg: 'bg-rose-50', text: 'text-rose-700' },
  { dot: 'bg-cyan-500', border: 'border-l-cyan-500', ring: 'ring-cyan-200', bg: 'bg-cyan-50', text: 'text-cyan-700' },
  { dot: 'bg-indigo-500', border: 'border-l-indigo-500', ring: 'ring-indigo-200', bg: 'bg-indigo-50', text: 'text-indigo-700' },
  { dot: 'bg-orange-500', border: 'border-l-orange-500', ring: 'ring-orange-200', bg: 'bg-orange-50', text: 'text-orange-700' },
]

function getPermissionGroupKey(code) {
  const parts = code.split('_')
  if (parts.length <= 1) return parts[0]
  const last = parts[parts.length - 1]
  if (ACTION_SUFFIXES.has(last)) return parts.slice(0, -1).join('_')
  return parts[0]
}

function groupLabel(key) {
  return GROUP_LABELS[key] || key.replace(/_/g, ' ')
}

function setsEqual(a, b) {
  if (a.length !== b.length) return false
  const setA = new Set(a)
  return b.every((id) => setA.has(id))
}

const inputClass = 'w-full rounded-xl border border-neutral-200 bg-white px-3.5 py-2 text-sm text-neutral-900 outline-none transition-all placeholder:text-neutral-400 focus:border-neutral-400 focus:ring-2 focus:ring-neutral-100'

function PermissionToggle({ permission, checked, onChange, diff }) {
  return (
    <label
      className={`flex cursor-pointer items-start gap-3 rounded-lg border px-3 py-2.5 transition-colors ${
        checked
          ? 'border-emerald-200 bg-emerald-50/60'
          : 'border-neutral-100 bg-white hover:border-neutral-200 hover:bg-neutral-50'
      } ${diff === 'added' ? 'ring-1 ring-emerald-300' : ''} ${diff === 'removed' ? 'ring-1 ring-red-200 opacity-70' : ''}`}
    >
      <input
        type="checkbox"
        className="mt-0.5 size-4 shrink-0 rounded border-neutral-300 text-emerald-600 focus:ring-emerald-500"
        checked={checked}
        onChange={() => onChange(permission.permissionId)}
      />
      <div className="min-w-0 flex-1">
        <div className="flex flex-wrap items-center gap-2">
          <p className="text-sm font-medium text-neutral-900">{permission.code}</p>
          {diff === 'added' ? (
            <span className="rounded-full bg-emerald-100 px-1.5 py-0.5 text-[10px] font-semibold text-emerald-700">Mới</span>
          ) : null}
          {diff === 'removed' ? (
            <span className="rounded-full bg-red-100 px-1.5 py-0.5 text-[10px] font-semibold text-red-600">Bỏ</span>
          ) : null}
        </div>
        <p className="text-xs text-neutral-500">{permission.name}</p>
        {permission.description ? (
          <p className="mt-0.5 text-[11px] text-neutral-400">{permission.description}</p>
        ) : null}
      </div>
    </label>
  )
}

function RolePermissionManagementPage() {
  const [roles, setRoles] = useState([])
  const [permissions, setPermissions] = useState([])
  const [selectedRoleId, setSelectedRoleId] = useState(null)
  const [selectedPermissionIds, setSelectedPermissionIds] = useState([])
  const [baselinePermissionIds, setBaselinePermissionIds] = useState([])
  const [reason, setReason] = useState('')
  const [loading, setLoading] = useState(true)
  const [refreshing, setRefreshing] = useState(false)
  const [saving, setSaving] = useState(false)
  const [roleSearch, setRoleSearch] = useState('')
  const [permissionSearch, setPermissionSearch] = useState('')
  const [collapsedGroups, setCollapsedGroups] = useState({})

  const selectedRole = useMemo(
    () => roles.find((role) => role.roleId === selectedRoleId),
    [roles, selectedRoleId],
  )

  const isDirty = useMemo(
    () => !setsEqual(selectedPermissionIds, baselinePermissionIds),
    [selectedPermissionIds, baselinePermissionIds],
  )

  const baselineSet = useMemo(() => new Set(baselinePermissionIds), [baselinePermissionIds])
  const selectedSet = useMemo(() => new Set(selectedPermissionIds), [selectedPermissionIds])

  const loadData = useCallback(async () => {
    const [roleData, permissionData] = await Promise.all([getRoles(), getPermissions()])
    setRoles(roleData)
    setPermissions(permissionData)
    setSelectedRoleId((current) => {
      const role = roleData.find((item) => item.roleId === current) ?? roleData[0]
      if (role) {
        const ids = role.permissions.map((item) => item.permissionId)
        setSelectedPermissionIds(ids)
        setBaselinePermissionIds(ids)
      }
      return role?.roleId ?? null
    })
  }, [])

  useEffect(() => {
     
    loadData()
      .catch(() => toast.error('Không thể tải vai trò và quyền.'))
      .finally(() => setLoading(false))
  }, [loadData])

  const refresh = async () => {
    setRefreshing(true)
    try {
      await loadData()
      toast.success('Đã làm mới dữ liệu.')
    } catch {
      toast.error('Không thể làm mới dữ liệu.')
    } finally {
      setRefreshing(false)
    }
  }

  const selectRole = (role) => {
    if (isDirty) {
      const confirmed = window.confirm('Bạn có thay đổi chưa lưu. Chuyển vai trò sẽ bỏ các thay đổi này. Tiếp tục?')
      if (!confirmed) return
    }
    const ids = role.permissions.map((item) => item.permissionId)
    setSelectedRoleId(role.roleId)
    setSelectedPermissionIds(ids)
    setBaselinePermissionIds(ids)
    setReason('')
    setPermissionSearch('')
  }

  const togglePermission = (permissionId) => {
    setSelectedPermissionIds((current) =>
      current.includes(permissionId)
        ? current.filter((item) => item !== permissionId)
        : [...current, permissionId],
    )
  }

  const toggleGroup = (groupPermissions, selectAll) => {
    const groupIds = groupPermissions.map((p) => p.permissionId)
    setSelectedPermissionIds((current) => {
      if (selectAll) {
        return [...new Set([...current, ...groupIds])]
      }
      const groupIdSet = new Set(groupIds)
      return current.filter((id) => !groupIdSet.has(id))
    })
  }

  const resetChanges = () => {
    setSelectedPermissionIds([...baselinePermissionIds])
    setReason('')
  }

  const save = async () => {
    if (!selectedRole) return
    if (!reason.trim()) {
      toast.error('Vui lòng nhập lý do thay đổi (audit log).')
      return
    }
    try {
      setSaving(true)
      const updated = await updateRolePermissions(selectedRole.roleId, selectedPermissionIds, reason.trim())
      setRoles((current) => current.map((role) => (role.roleId === updated.roleId ? updated : role)))
      const ids = updated.permissions.map((item) => item.permissionId)
      setSelectedPermissionIds(ids)
      setBaselinePermissionIds(ids)
      setReason('')
      toast.success('Đã cập nhật quyền vai trò. API áp dụng ngay; menu sẽ làm mới khi chuyển tab hoặc F5.')
      window.dispatchEvent(new Event('auth:session-refreshed'))
    } catch (error) {
      toast.error(error.message || 'Không thể cập nhật quyền vai trò.')
    } finally {
      setSaving(false)
    }
  }

  const filteredRoles = useMemo(() => {
    const q = roleSearch.trim().toLowerCase()
    if (!q) return roles
    return roles.filter((role) =>
      role.name.toLowerCase().includes(q)
      || role.code.toLowerCase().includes(q)
      || (role.description ?? '').toLowerCase().includes(q),
    )
  }, [roles, roleSearch])

  const groupedPermissions = useMemo(() => {
    const q = permissionSearch.trim().toLowerCase()
    const filtered = permissions.filter((p) =>
      !q
      || p.code.toLowerCase().includes(q)
      || (p.name ?? '').toLowerCase().includes(q)
      || (p.description ?? '').toLowerCase().includes(q),
    )
    const groups = new Map()
    filtered.forEach((p) => {
      const key = getPermissionGroupKey(p.code)
      if (!groups.has(key)) groups.set(key, [])
      groups.get(key).push(p)
    })
    return Array.from(groups.entries())
      .sort(([a], [b]) => a.localeCompare(b))
      .map(([key, items]) => ({
        key,
        label: groupLabel(key),
        items: items.sort((a, b) => a.code.localeCompare(b.code)),
      }))
  }, [permissions, permissionSearch])

  const selectedRoleIndex = roles.findIndex((r) => r.roleId === selectedRoleId)
  const accent = ROLE_ACCENTS[selectedRoleIndex >= 0 ? selectedRoleIndex % ROLE_ACCENTS.length : 0]

  if (loading) return <AppLoading />

  return (
    <>
      <div className={isDirty ? 'pb-28' : undefined}>
      <PageHeader
        eyebrow="Quản trị hệ thống"
        title="Vai trò & Quyền"
        description="Cấu hình ma trận RBAC — gán quyền cho từng vai trò. Mọi thay đổi được ghi vào audit log."
        onRefresh={refresh}
        refreshing={refreshing}
      />

      {/* Summary strip */}
      <div className="mb-5 grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        {[
          { label: 'Vai trò', value: roles.length, icon: Shield },
          { label: 'Quyền trong catalog', value: permissions.length, icon: ShieldCheck },
          { label: 'Đã chọn', value: selectedPermissionIds.length, icon: Check },
          { label: 'Tài khoản (vai trò hiện tại)', value: selectedRole?.accountCount ?? 0, icon: Users },
        ].map(({ label, value, icon: Icon }) => (
          <Card key={label} className="flex items-center gap-3 !p-4">
            <div className="flex size-9 shrink-0 items-center justify-center rounded-lg bg-neutral-100 text-neutral-600">
              <Icon size={16} />
            </div>
            <div>
              <p className="text-xs text-neutral-400">{label}</p>
              <p className="text-xl font-semibold text-neutral-900">{value}</p>
            </div>
          </Card>
        ))}
      </div>

      <div className={`grid gap-5 lg:grid-cols-[minmax(260px,300px)_1fr] lg:items-start ${isDirty ? 'pb-24' : ''}`}>
        {/* ── Role sidebar ── */}
        <Card className="!p-0 overflow-hidden lg:sticky lg:top-6">
          <div className="border-b border-neutral-100 px-4 py-3">
            <p className="text-sm font-semibold text-neutral-900">Vai trò</p>
            <div className="relative mt-2">
              <Search size={14} className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-neutral-400" />
              <input
                type="search"
                placeholder="Tìm vai trò..."
                value={roleSearch}
                onChange={(e) => setRoleSearch(e.target.value)}
                className={`${inputClass} pl-9 py-2`}
              />
            </div>
          </div>
          <div className="sidebar-scroll-hide max-h-[calc(100vh-280px)] overflow-y-auto divide-y divide-neutral-100">
            {filteredRoles.length === 0 ? (
              <p className="px-4 py-6 text-center text-sm text-neutral-400">Không tìm thấy vai trò.</p>
            ) : (
              filteredRoles.map((role, index) => {
                const isActive = role.roleId === selectedRoleId
                const roleAccent = ROLE_ACCENTS[index % ROLE_ACCENTS.length]
                const pct = permissions.length
                  ? Math.round((role.permissions.length / permissions.length) * 100)
                  : 0
                return (
                  <button
                    key={role.roleId}
                    type="button"
                    onClick={() => selectRole(role)}
                    className={`w-full px-4 py-3 text-left transition-colors border-l-2 ${
                      isActive ? `${roleAccent.bg} ${roleAccent.border}` : 'hover:bg-neutral-50 border-l-transparent'
                    }`}
                  >
                    <div className="flex items-start justify-between gap-2">
                      <div className="min-w-0">
                        <div className="flex items-center gap-2">
                          <span className={`size-2 shrink-0 rounded-full ${roleAccent.dot}`} />
                          <p className="truncate text-sm font-semibold text-neutral-900">{role.name}</p>
                          {role.systemRole ? (
                            <Lock size={11} className="shrink-0 text-neutral-400" aria-label="Vai trò hệ thống" />
                          ) : null}
                        </div>
                        <p className="mt-0.5 truncate text-[11px] font-mono text-neutral-400">{role.code}</p>
                      </div>
                      <div className="shrink-0 text-right">
                        <p className="text-xs font-semibold text-neutral-700">{role.permissions.length}</p>
                        <p className="text-[10px] text-neutral-400">quyền</p>
                      </div>
                    </div>
                    <div className="mt-2 flex items-center gap-2">
                      <div className="h-1 flex-1 overflow-hidden rounded-full bg-neutral-100">
                        <div
                          className={`h-full rounded-full ${roleAccent.dot}`}
                          style={{ width: `${pct}%` }}
                        />
                      </div>
                      <span className="text-[10px] text-neutral-400">{role.accountCount} TK</span>
                    </div>
                  </button>
                )
              })
            )}
          </div>
        </Card>

        {/* ── Permission editor ── */}
        <div className="space-y-4">
          {selectedRole ? (
            <Card>
              <div className="flex flex-wrap items-start justify-between gap-3">
                <div>
                  <div className="flex flex-wrap items-center gap-2">
                    <span className={`rounded-full px-2.5 py-0.5 text-xs font-semibold ${accent.bg} ${accent.text}`}>
                      {selectedRole.code}
                    </span>
                    {selectedRole.systemRole ? (
                      <span className="inline-flex items-center gap-1 rounded-full bg-neutral-100 px-2 py-0.5 text-[11px] text-neutral-500">
                        <Lock size={10} /> Vai trò hệ thống
                      </span>
                    ) : null}
                    {isDirty ? (
                      <span className="inline-flex items-center gap-1 rounded-full bg-amber-50 px-2 py-0.5 text-[11px] font-medium text-amber-700">
                        <AlertTriangle size={10} /> Chưa lưu
                      </span>
                    ) : null}
                  </div>
                  <h2 className="mt-1 text-lg font-semibold text-neutral-900">{selectedRole.name}</h2>
                  {selectedRole.description ? (
                    <p className="mt-0.5 text-sm text-neutral-500">{selectedRole.description}</p>
                  ) : null}
                </div>
                <div className="text-right">
                  <p className="text-2xl font-bold text-neutral-900">{selectedPermissionIds.length}</p>
                  <p className="text-xs text-neutral-400">/ {permissions.length} quyền</p>
                </div>
              </div>

              <div className="relative mt-4">
                <Search size={14} className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-neutral-400" />
                <input
                  type="search"
                  placeholder="Tìm quyền theo mã, tên..."
                  value={permissionSearch}
                  onChange={(e) => setPermissionSearch(e.target.value)}
                  className={`${inputClass} pl-9 py-2`}
                />
              </div>
            </Card>
          ) : null}

          {groupedPermissions.length === 0 ? (
            <Card>
              <p className="text-center text-sm text-neutral-400">Không tìm thấy quyền phù hợp.</p>
            </Card>
          ) : (
            groupedPermissions.map(({ key, label, items }) => {
              const collapsed = collapsedGroups[key]
              const selectedInGroup = items.filter((p) => selectedSet.has(p.permissionId)).length
              const allSelected = selectedInGroup === items.length
              const someSelected = selectedInGroup > 0 && !allSelected

              return (
                <Card key={key} className="!p-0 overflow-hidden">
                  <div className="flex items-center gap-3 border-b border-neutral-100 px-4 py-3">
                    <button
                      type="button"
                      onClick={() => setCollapsedGroups((prev) => ({ ...prev, [key]: !prev[key] }))}
                      className="flex min-w-0 flex-1 items-center gap-2 text-left"
                    >
                      {collapsed ? <ChevronRight size={15} className="shrink-0 text-neutral-400" /> : <ChevronDown size={15} className="shrink-0 text-neutral-400" />}
                      <span className="truncate text-sm font-semibold text-neutral-900">{label}</span>
                      <span className="shrink-0 rounded-full bg-neutral-100 px-2 py-0.5 text-[11px] font-medium text-neutral-600">
                        {selectedInGroup}/{items.length}
                      </span>
                    </button>
                    <button
                      type="button"
                      onClick={() => toggleGroup(items, !allSelected)}
                      className="shrink-0 text-xs font-medium text-neutral-500 transition-colors hover:text-neutral-900"
                    >
                      {allSelected ? 'Bỏ chọn nhóm' : someSelected ? 'Chọn hết' : 'Chọn hết'}
                    </button>
                  </div>
                  {!collapsed ? (
                    <div className="grid gap-2 p-3 sm:grid-cols-2">
                      {items.map((permission) => {
                        const checked = selectedSet.has(permission.permissionId)
                        let diff = null
                        if (checked && !baselineSet.has(permission.permissionId)) diff = 'added'
                        if (!checked && baselineSet.has(permission.permissionId)) diff = 'removed'
                        return (
                          <PermissionToggle
                            key={permission.permissionId}
                            permission={permission}
                            checked={checked}
                            diff={diff}
                            onChange={togglePermission}
                          />
                        )
                      })}
                    </div>
                  ) : null}
                </Card>
              )
            })
          )}
        </div>
      </div>
      </div>

      {/* Sticky save bar — offset past permanent drawer (MUI lg = 1200px, width 260) */}
      {isDirty ? (
        <div className="fixed inset-x-0 bottom-0 z-30 border-t border-neutral-200 bg-white/95 px-4 py-3 shadow-[0_-4px_24px_rgba(0,0,0,.06)] backdrop-blur-sm min-[1200px]:left-[260px]">
          <div className="mx-auto flex max-w-6xl flex-col gap-3 sm:flex-row sm:items-center">
            <div className="flex min-w-0 flex-1 items-center gap-2">
              <AlertTriangle size={16} className="shrink-0 text-amber-500" />
              <input
                type="text"
                placeholder="Lý do thay đổi (bắt buộc — ghi audit log)..."
                value={reason}
                onChange={(e) => setReason(e.target.value)}
                className={`${inputClass} min-w-0 flex-1 py-2`}
              />
            </div>
            <div className="flex shrink-0 items-center gap-2">
              <Button type="button" variant="ghost" size="sm" onClick={resetChanges}>
                Hoàn tác
              </Button>
              <Button type="button" size="sm" disabled={saving || !reason.trim()} onClick={save}>
                {saving ? 'Đang lưu…' : 'Lưu thay đổi'}
              </Button>
            </div>
          </div>
        </div>
      ) : null}
    </>
  )
}

export default RolePermissionManagementPage
