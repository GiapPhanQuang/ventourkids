import { useCallback, useEffect, useMemo, useState } from 'react'
import {
  MonitorSmartphone,
  Search,
  ShieldAlert,
  ShieldCheck,
  Timer,
  WifiOff,
} from 'lucide-react'
import { toast } from 'sonner'

import { getSessions, revokeSession } from '../api/adminManagementApi'
import AppLoading from '../../../shared/components/AppLoading'
import ConfirmDialog from '../../../shared/components/ConfirmDialog'
import Button from '../../../shared/components/ui/Button'
import Card from '../../../shared/components/ui/Card'
import EmptyState from '../../../shared/components/ui/EmptyState'
import PageHeader from '../../../shared/components/ui/PageHeader'

const inputClass =
  'w-full rounded-lg border border-neutral-200 bg-white px-3 py-2 text-sm text-neutral-900 outline-none transition-[border-color,box-shadow] duration-200 placeholder:text-neutral-400 focus-visible:border-neutral-400 focus-visible:ring-2 focus-visible:ring-neutral-100'

function formatDateTime(value) {
  if (!value) return '—'
  const parsed = new Date(value)
  if (Number.isNaN(parsed.getTime())) return String(value)
  return parsed.toLocaleString('vi-VN')
}

function MetricCard({ icon: Icon, label, value, hint }) {
  return (
    <div className="rounded-xl border border-neutral-200 bg-white px-4 py-3">
      <div className="flex items-center gap-2 text-[11px] font-semibold uppercase tracking-wide text-neutral-500">
        <Icon size={13} aria-hidden />
        {label}
      </div>
      <p className="mt-1.5 text-2xl font-semibold tabular-nums text-neutral-950">{value}</p>
      {hint ? <p className="mt-0.5 text-xs text-neutral-500">{hint}</p> : null}
    </div>
  )
}

function SessionManagementPage() {
  const [rows, setRows] = useState([])
  const [total, setTotal] = useState(0)
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(10)
  const [active, setActive] = useState('true')
  const [keyword, setKeyword] = useState('')
  const [appliedKeyword, setAppliedKeyword] = useState('')
  const [loading, setLoading] = useState(true)
  const [refreshing, setRefreshing] = useState(false)
  const [pending, setPending] = useState(null)
  const [revoking, setRevoking] = useState(false)

  const load = useCallback(async () => {
    const data = await getSessions({
      page,
      size,
      active: active === '' ? undefined : active,
      keyword: appliedKeyword || undefined,
      sort: 'createdAt,desc',
    })
    setRows(Array.isArray(data?.content) ? data.content : [])
    setTotal(Number(data?.totalElements || 0))
  }, [active, appliedKeyword, page, size])

  useEffect(() => {
    setLoading(true)
    load()
      .catch((error) => toast.error(error.message || 'Không thể tải phiên đăng nhập'))
      .finally(() => setLoading(false))
  }, [load])

  const refresh = async () => {
    setRefreshing(true)
    try {
      await load()
      toast.success('Đã làm mới danh sách phiên.')
    } catch (error) {
      toast.error(error.message || 'Không thể làm mới dữ liệu.')
    } finally {
      setRefreshing(false)
    }
  }

  const confirmRevoke = async () => {
    if (!pending?.sessionId) return
    setRevoking(true)
    try {
      await revokeSession(pending.sessionId)
      toast.success('Đã vô hiệu hóa phiên. Thiết bị đó sẽ phải đăng nhập lại khi access token hết hạn.')
      setPending(null)
      await load()
    } catch (error) {
      toast.error(error.message || 'Không thể vô hiệu hóa phiên đăng nhập')
    } finally {
      setRevoking(false)
    }
  }

  const activeCount = useMemo(() => rows.filter((row) => row.active).length, [rows])
  const pageCount = Math.max(1, Math.ceil(total / size) || 1)

  if (loading) return <AppLoading />

  return (
    <div className="space-y-5">
      <PageHeader
        crumbs={[
          { label: 'Quản trị', to: '/management/system-policies' },
          { label: 'Phiên đăng nhập' },
        ]}
        title="Quản lý phiên đăng nhập"
        description="Xem thiết bị đang giữ refresh token và buộc đăng xuất khi mất máy, nghỉ việc hoặc nghi ngờ lộ tài khoản."
        onRefresh={refresh}
        refreshing={refreshing}
      />

      <div
        role="status"
        className="flex items-start gap-3 rounded-xl border border-sky-200 bg-sky-50 px-4 py-3 text-sm text-sky-950"
      >
        <ShieldAlert className="mt-0.5 shrink-0 text-sky-700" size={16} aria-hidden />
        <p>
          Vô hiệu hóa sẽ xóa refresh token trên Redis. Access token hiện tại vẫn dùng được tới khi hết hạn (khoảng 1 giờ).
        </p>
      </div>

      <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-3">
        <MetricCard icon={MonitorSmartphone} label="Phiên trên trang này" value={rows.length} hint={`${total} tổng theo bộ lọc`} />
        <MetricCard icon={ShieldCheck} label="Đang hoạt động" value={activeCount} hint="Refresh token còn hiệu lực" />
        <MetricCard icon={Timer} label="Trang" value={`${page + 1}/${pageCount}`} hint={`${size} dòng mỗi trang`} />
      </div>

      <Card className="space-y-4">
        <div className="flex flex-col gap-3 lg:flex-row lg:items-end lg:justify-between">
          <label className="relative block w-full lg:max-w-md">
            <span className="sr-only">Tìm phiên</span>
            <Search size={15} className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-neutral-400" aria-hidden />
            <input
              value={keyword}
              onChange={(event) => setKeyword(event.target.value)}
              onKeyDown={(event) => {
                if (event.key === 'Enter') {
                  setAppliedKeyword(keyword.trim())
                  setPage(0)
                }
              }}
              placeholder="Tìm theo tên, email, thiết bị, IP…"
              className={`${inputClass} pl-9`}
            />
          </label>
          <div className="flex flex-wrap items-end gap-2">
            <label>
              <span className="mb-1.5 block text-[11px] font-semibold uppercase tracking-wide text-neutral-500">
                Trạng thái
              </span>
              <select
                className={`${inputClass} min-w-[12rem] cursor-pointer`}
                value={active}
                onChange={(event) => {
                  setActive(event.target.value)
                  setPage(0)
                }}
              >
                <option value="">Tất cả</option>
                <option value="true">Đang hoạt động</option>
                <option value="false">Không hoạt động</option>
              </select>
            </label>
            <Button
              type="button"
              size="sm"
              variant="outline"
              onClick={() => {
                setAppliedKeyword(keyword.trim())
                setPage(0)
              }}
            >
              Áp dụng
            </Button>
          </div>
        </div>
      </Card>

      <Card padded={false} className="overflow-hidden">
        {rows.length === 0 ? (
          <EmptyState
            icon={WifiOff}
            title="Không có phiên đăng nhập"
            description="Không có refresh token Redis khớp bộ lọc. Đăng nhập một tài khoản rồi làm mới trang — phiên sẽ hiện ở đây."
          />
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full min-w-[880px] text-left text-sm">
              <thead>
                <tr className="border-b border-neutral-200 bg-neutral-50 text-[11px] font-semibold uppercase tracking-wide text-neutral-500">
                  <th className="px-4 py-3">Tài khoản</th>
                  <th className="px-4 py-3">Thiết bị</th>
                  <th className="px-4 py-3">Địa chỉ IP</th>
                  <th className="px-4 py-3">Hết hạn</th>
                  <th className="px-4 py-3">Trạng thái</th>
                  <th className="px-4 py-3 text-right">Thao tác</th>
                </tr>
              </thead>
              <tbody>
                {rows.map((row) => (
                  <tr key={row.sessionId} className="border-b border-neutral-100 last:border-0 hover:bg-neutral-50">
                    <td className="px-4 py-3">
                      <p className="font-semibold text-neutral-950">{row.accountName || '—'}</p>
                      <p className="text-xs text-neutral-500">{row.email || row.accountId || '—'}</p>
                    </td>
                    <td className="px-4 py-3 text-neutral-700">
                      <p>{row.deviceId || 'Không rõ'}</p>
                      {row.userAgent ? (
                        <p className="max-w-xs truncate text-xs text-neutral-400" title={row.userAgent}>
                          {row.userAgent}
                        </p>
                      ) : null}
                    </td>
                    <td className="px-4 py-3 font-mono text-xs text-neutral-700">{row.ipAddress || '—'}</td>
                    <td className="px-4 py-3 tabular-nums text-neutral-700">{formatDateTime(row.expiresAt)}</td>
                    <td className="px-4 py-3">
                      <span
                        className={`inline-flex rounded-md border px-1.5 py-0.5 text-[10px] font-semibold ${
                          row.active
                            ? 'border-emerald-200 bg-emerald-50 text-emerald-800'
                            : 'border-neutral-200 bg-neutral-100 text-neutral-600'
                        }`}
                      >
                        {row.active ? 'Đang hoạt động' : 'Không hoạt động'}
                      </span>
                    </td>
                    <td className="px-4 py-3 text-right">
                      <Button
                        type="button"
                        size="sm"
                        variant="danger"
                        disabled={!row.active}
                        onClick={() => setPending(row)}
                      >
                        Vô hiệu hóa
                      </Button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
        <div className="flex flex-wrap items-center justify-between gap-3 border-t border-neutral-100 px-4 py-3 text-sm text-neutral-600">
          <p>{total} phiên</p>
          <div className="flex items-center gap-2">
            <label className="flex items-center gap-2">
              <span className="text-xs">Mỗi trang</span>
              <select
                className={`${inputClass} w-20 cursor-pointer py-1.5`}
                value={size}
                onChange={(event) => {
                  setSize(Number(event.target.value))
                  setPage(0)
                }}
              >
                {[10, 20, 50].map((option) => (
                  <option key={option} value={option}>{option}</option>
                ))}
              </select>
            </label>
            <Button type="button" size="sm" variant="ghost" disabled={page === 0} onClick={() => setPage((current) => current - 1)}>
              Trước
            </Button>
            <Button
              type="button"
              size="sm"
              variant="ghost"
              disabled={page + 1 >= pageCount}
              onClick={() => setPage((current) => current + 1)}
            >
              Sau
            </Button>
          </div>
        </div>
      </Card>

      <ConfirmDialog
        open={Boolean(pending)}
        title="Vô hiệu hóa phiên đăng nhập"
        description={
          pending
            ? `Buộc đăng xuất ${pending.accountName || 'tài khoản này'} trên thiết bị ${pending.deviceId || 'không rõ'}. Refresh token sẽ bị xóa ngay.`
            : ''
        }
        confirmText={revoking ? 'Đang xử lý…' : 'Vô hiệu hóa'}
        cancelText="Hủy"
        onClose={() => (revoking ? null : setPending(null))}
        onConfirm={confirmRevoke}
      />
    </div>
  )
}

export default SessionManagementPage
