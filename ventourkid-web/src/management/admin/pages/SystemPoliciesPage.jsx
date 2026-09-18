import { useCallback, useEffect, useMemo, useState } from 'react'
import {
  AlertTriangle,
  Bot,
  Check,
  HardDrive,
  Image,
  Bell,
  MapPin,
  Newspaper,
  RotateCcw,
  Save,
  Search,
  Settings2,
  Shield,
} from 'lucide-react'
import { toast } from 'sonner'

import { getSystemPolicies, updateSystemPolicy } from '../api/adminManagementApi'
import AppLoading from '../../../shared/components/AppLoading'
import Button from '../../../shared/components/ui/Button'
import Card from '../../../shared/components/ui/Card'
import PageHeader from '../../../shared/components/ui/PageHeader'

const CATEGORY_META = {
  SECURITY: {
    label: 'Bảo mật',
    icon: Shield,
    chip: 'bg-rose-50 text-rose-800 border-rose-200',
    accent: 'border-l-rose-500',
  },
  TRACKING: {
    label: 'Theo dõi HDV',
    icon: MapPin,
    chip: 'bg-sky-50 text-sky-800 border-sky-200',
    accent: 'border-l-sky-500',
  },
  AI: {
    label: 'Trợ lý AI',
    icon: Bot,
    chip: 'bg-emerald-50 text-emerald-800 border-emerald-200',
    accent: 'border-l-emerald-500',
  },
  AI_CONFIG: {
    label: 'Cấu hình AI',
    icon: Bot,
    chip: 'bg-teal-50 text-teal-800 border-teal-200',
    accent: 'border-l-teal-500',
  },
  MEDIA: {
    label: 'Hình ảnh / media',
    icon: Image,
    chip: 'bg-amber-50 text-amber-900 border-amber-200',
    accent: 'border-l-amber-500',
  },
  NOTIFICATION: {
    label: 'Thông báo',
    icon: Bell,
    chip: 'bg-violet-50 text-violet-800 border-violet-200',
    accent: 'border-l-violet-500',
  },
  CONSENT: {
    label: 'Đồng ý phụ huynh',
    icon: Check,
    chip: 'bg-cyan-50 text-cyan-800 border-cyan-200',
    accent: 'border-l-cyan-500',
  },
  RETENTION: {
    label: 'Lưu trữ dữ liệu',
    icon: HardDrive,
    chip: 'bg-slate-100 text-slate-700 border-slate-200',
    accent: 'border-l-slate-500',
  },
  BLOG: {
    label: 'Tin tức / blog',
    icon: Newspaper,
    chip: 'bg-orange-50 text-orange-800 border-orange-200',
    accent: 'border-l-orange-500',
  },
  FEATURE: {
    label: 'Tính năng',
    icon: Settings2,
    chip: 'bg-indigo-50 text-indigo-800 border-indigo-200',
    accent: 'border-l-indigo-500',
  },
}

const inputClass =
  'w-full rounded-lg border border-neutral-200 bg-white px-3 py-2 text-sm text-neutral-900 outline-none transition-[border-color,box-shadow] duration-200 placeholder:text-neutral-400 focus:border-neutral-400 focus:ring-2 focus:ring-neutral-100 disabled:bg-neutral-50 disabled:text-neutral-400'

function categoryMeta(category) {
  return (
    CATEGORY_META[category] || {
      label: category || 'Khác',
      icon: Settings2,
      chip: 'bg-neutral-100 text-neutral-700 border-neutral-200',
      accent: 'border-l-neutral-400',
    }
  )
}

function detectValueKind(value) {
  const normalized = String(value ?? '').trim()
  if (normalized === 'true' || normalized === 'false') return 'boolean'
  if (normalized !== '' && /^-?\d+(\.\d+)?$/.test(normalized)) return 'number'
  if (
    normalized.length > 80 ||
    normalized.startsWith('{') ||
    normalized.startsWith('[') ||
    normalized.includes('\n')
  ) {
    return 'multiline'
  }
  return 'text'
}

function formatUpdatedAt(value) {
  if (!value) return '—'
  try {
    return new Intl.DateTimeFormat('vi-VN', {
      dateStyle: 'short',
      timeStyle: 'short',
    }).format(new Date(value))
  } catch {
    return String(value)
  }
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

function PolicyValueEditor({ policy, value, disabled, onChange }) {
  const kind = detectValueKind(policy.value)
  const fieldId = `policy-value-${policy.code}`

  if (kind === 'boolean') {
    const checked = String(value).trim() === 'true'
    return (
      <div className="flex items-center gap-3">
        <button
          type="button"
          id={fieldId}
          role="switch"
          aria-checked={checked}
          aria-label={`Giá trị ${policy.name}`}
          disabled={disabled}
          onClick={() => onChange(checked ? 'false' : 'true')}
          className={`relative inline-flex h-7 w-12 shrink-0 cursor-pointer items-center rounded-full border transition-colors duration-200 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-neutral-400 focus-visible:ring-offset-2 disabled:cursor-not-allowed disabled:opacity-50 ${
            checked ? 'border-emerald-500 bg-emerald-500' : 'border-neutral-300 bg-neutral-200'
          }`}
        >
          <span
            className={`inline-block size-5 rounded-full bg-white shadow transition-transform duration-200 ${
              checked ? 'translate-x-6' : 'translate-x-1'
            }`}
          />
        </button>
        <span className={`text-sm font-medium ${checked ? 'text-emerald-700' : 'text-neutral-500'}`}>
          {checked ? 'Bật' : 'Tắt'}
        </span>
      </div>
    )
  }

  if (kind === 'multiline') {
    return (
      <textarea
        id={fieldId}
        aria-label={`Giá trị ${policy.name}`}
        disabled={disabled}
        value={value ?? ''}
        onChange={(event) => onChange(event.target.value)}
        rows={4}
        className={`${inputClass} min-h-[96px] resize-y font-mono text-xs leading-relaxed`}
      />
    )
  }

  return (
    <input
      id={fieldId}
      type={kind === 'number' ? 'number' : 'text'}
      aria-label={`Giá trị ${policy.name}`}
      disabled={disabled}
      value={value ?? ''}
      onChange={(event) => onChange(event.target.value)}
      className={inputClass}
    />
  )
}

function PolicyRow({
  policy,
  draft,
  dirty,
  saving,
  onDraftChange,
  onSave,
  onReset,
}) {
  const meta = categoryMeta(policy.category)
  const CategoryIcon = meta.icon

  return (
    <article
      className={`rounded-xl border border-neutral-200 bg-white transition-colors duration-200 ${
        dirty ? 'border-amber-300 shadow-sm' : 'hover:border-neutral-300'
      }`}
    >
      <div className={`border-l-4 ${meta.accent} rounded-xl p-4 sm:p-5`}>
        <div className="flex flex-col gap-4 lg:flex-row lg:items-start lg:justify-between">
          <div className="min-w-0 flex-1 space-y-2">
            <div className="flex flex-wrap items-center gap-2">
              <h3 className="text-sm font-semibold text-neutral-950">{policy.name}</h3>
              <span
                className={`inline-flex items-center gap-1 rounded-md border px-1.5 py-0.5 text-[10px] font-semibold ${meta.chip}`}
              >
                <CategoryIcon size={11} aria-hidden />
                {meta.label}
              </span>
              {dirty ? (
                <span className="inline-flex items-center gap-1 rounded-md bg-amber-50 px-1.5 py-0.5 text-[10px] font-semibold text-amber-800">
                  <AlertTriangle size={11} aria-hidden />
                  Chưa lưu
                </span>
              ) : null}
            </div>
            <p className="font-mono text-[11px] text-neutral-400">{policy.code}</p>
            {policy.description ? (
              <p className="max-w-2xl text-xs leading-relaxed text-neutral-500">{policy.description}</p>
            ) : null}
            <p className="text-[11px] text-neutral-400">
              Cập nhật lần cuối: {formatUpdatedAt(policy.updatedAt)}
            </p>
          </div>

          <div className="w-full space-y-3 lg:w-[min(100%,28rem)]">
            <div>
              <label
                htmlFor={`policy-value-${policy.code}`}
                className="mb-1.5 block text-[11px] font-semibold uppercase tracking-wide text-neutral-500"
              >
                Giá trị
              </label>
              <PolicyValueEditor
                policy={policy}
                value={draft}
                disabled={saving}
                onChange={onDraftChange}
              />
            </div>
            <div className="flex flex-wrap items-center justify-end gap-2">
              <Button
                type="button"
                size="sm"
                variant="ghost"
                icon={<RotateCcw size={13} />}
                disabled={!dirty || saving}
                onClick={onReset}
                aria-label={`Hoàn tác ${policy.name}`}
              >
                Hoàn tác
              </Button>
              <Button
                type="button"
                size="sm"
                variant="dark"
                icon={saving ? null : <Save size={13} />}
                disabled={!dirty || saving}
                onClick={onSave}
                aria-label={`Lưu ${policy.name}`}
              >
                {saving ? 'Đang lưu…' : 'Lưu'}
              </Button>
            </div>
          </div>
        </div>
      </div>
    </article>
  )
}

function SystemPoliciesPage() {
  const [policies, setPolicies] = useState([])
  const [drafts, setDrafts] = useState({})
  const [loading, setLoading] = useState(true)
  const [refreshing, setRefreshing] = useState(false)
  const [savingCode, setSavingCode] = useState(null)
  const [query, setQuery] = useState('')
  const [category, setCategory] = useState('ALL')
  const [dirtyOnly, setDirtyOnly] = useState(false)

  const loadPolicies = useCallback(async () => {
    const data = await getSystemPolicies()
    setPolicies(data)
    setDrafts(Object.fromEntries(data.map((item) => [item.code, item.value ?? ''])))
    return data
  }, [])

  useEffect(() => {
    loadPolicies()
      .catch(() => toast.error('Không thể tải chính sách hệ thống.'))
      .finally(() => setLoading(false))
  }, [loadPolicies])

  const refresh = async () => {
    setRefreshing(true)
    try {
      await loadPolicies()
      toast.success('Đã làm mới danh sách chính sách.')
    } catch {
      toast.error('Không thể làm mới dữ liệu.')
    } finally {
      setRefreshing(false)
    }
  }

  const dirtyCodes = useMemo(() => {
    const dirty = new Set()
    for (const policy of policies) {
      if ((drafts[policy.code] ?? '') !== (policy.value ?? '')) {
        dirty.add(policy.code)
      }
    }
    return dirty
  }, [policies, drafts])

  const categories = useMemo(() => {
    const counts = new Map()
    for (const policy of policies) {
      counts.set(policy.category, (counts.get(policy.category) || 0) + 1)
    }
    return [...counts.entries()]
      .sort(([a], [b]) => categoryMeta(a).label.localeCompare(categoryMeta(b).label, 'vi'))
      .map(([code, count]) => ({ code, count, ...categoryMeta(code) }))
  }, [policies])

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase()
    return policies
      .filter((policy) => (category === 'ALL' ? true : policy.category === category))
      .filter((policy) => (dirtyOnly ? dirtyCodes.has(policy.code) : true))
      .filter((policy) => {
        if (!q) return true
        return [policy.name, policy.code, policy.description, policy.category, policy.value]
          .filter(Boolean)
          .some((field) => String(field).toLowerCase().includes(q))
      })
      .sort((a, b) => {
        const cat = categoryMeta(a.category).label.localeCompare(categoryMeta(b.category).label, 'vi')
        if (cat !== 0) return cat
        return a.name.localeCompare(b.name, 'vi')
      })
  }, [policies, category, dirtyOnly, dirtyCodes, query])

  const grouped = useMemo(() => {
    const map = new Map()
    for (const policy of filtered) {
      if (!map.has(policy.category)) map.set(policy.category, [])
      map.get(policy.category).push(policy)
    }
    return [...map.entries()]
  }, [filtered])

  const updateDraft = (code, value) => {
    setDrafts((current) => ({ ...current, [code]: value }))
  }

  const resetDraft = (policy) => {
    setDrafts((current) => ({ ...current, [policy.code]: policy.value ?? '' }))
  }

  const save = async (policy) => {
    const nextValue = drafts[policy.code] ?? ''
    if (nextValue === (policy.value ?? '')) return
    setSavingCode(policy.code)
    try {
      const updated = await updateSystemPolicy(
        policy.code,
        nextValue,
        'Updated from admin console',
      )
      setPolicies((current) => current.map((item) => (item.code === updated.code ? updated : item)))
      setDrafts((current) => ({ ...current, [updated.code]: updated.value ?? '' }))
      toast.success(`Đã cập nhật “${updated.name}”.`)
    } catch (error) {
      toast.error(error.message || 'Không thể cập nhật chính sách.')
    } finally {
      setSavingCode(null)
    }
  }

  if (loading) return <AppLoading />

  return (
    <div className="space-y-5">
      <PageHeader
        crumbs={[
          { label: 'Quản trị', to: '/management/system-policies' },
          { label: 'Chính sách hệ thống' },
        ]}
        title="Chính sách hệ thống"
        description="Cấu hình tham số toàn cục cho bảo mật, theo dõi vị trí HDV, AI, media và thông báo. Mỗi thay đổi được ghi audit."
        onRefresh={refresh}
        refreshing={refreshing}
      />

      <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
        <MetricCard
          icon={Settings2}
          label="Tổng chính sách"
          value={policies.length}
          hint={`${categories.length} nhóm danh mục`}
        />
        <MetricCard
          icon={AlertTriangle}
          label="Chưa lưu"
          value={dirtyCodes.size}
          hint={dirtyCodes.size > 0 ? 'Có chỉnh sửa đang chờ lưu' : 'Không có thay đổi chờ lưu'}
        />
        <MetricCard
          icon={Search}
          label="Đang hiển thị"
          value={filtered.length}
          hint={category === 'ALL' ? 'Tất cả danh mục' : categoryMeta(category).label}
        />
        <MetricCard
          icon={Check}
          label="Trạng thái"
          value={dirtyCodes.size === 0 ? 'Đồng bộ' : 'Có diff'}
          hint="So với giá trị đã lưu trên server"
        />
      </div>

      <Card className="space-y-4">
        <div className="flex flex-col gap-3 lg:flex-row lg:items-center lg:justify-between">
          <label className="relative block w-full lg:max-w-md">
            <span className="sr-only">Tìm chính sách</span>
            <Search
              size={15}
              className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-neutral-400"
              aria-hidden
            />
            <input
              value={query}
              onChange={(event) => setQuery(event.target.value)}
              placeholder="Tìm theo tên, mã, mô tả…"
              className={`${inputClass} pl-9`}
            />
          </label>

          <label className="inline-flex cursor-pointer items-center gap-2 text-sm text-neutral-600">
            <input
              type="checkbox"
              checked={dirtyOnly}
              onChange={(event) => setDirtyOnly(event.target.checked)}
              className="size-4 rounded border-neutral-300 text-neutral-900 focus:ring-neutral-400"
            />
            Chỉ hiện chưa lưu
          </label>
        </div>

        <div className="flex flex-wrap gap-2" role="tablist" aria-label="Lọc theo danh mục">
          <button
            type="button"
            role="tab"
            aria-selected={category === 'ALL'}
            onClick={() => setCategory('ALL')}
            className={`cursor-pointer rounded-full border px-3 py-1.5 text-xs font-medium transition-colors duration-200 ${
              category === 'ALL'
                ? 'border-neutral-900 bg-neutral-900 text-white'
                : 'border-neutral-200 bg-white text-neutral-600 hover:border-neutral-300 hover:bg-neutral-50'
            }`}
          >
            Tất cả ({policies.length})
          </button>
          {categories.map((item) => {
            const Icon = item.icon
            const active = category === item.code
            return (
              <button
                key={item.code}
                type="button"
                role="tab"
                aria-selected={active}
                onClick={() => setCategory(item.code)}
                className={`inline-flex cursor-pointer items-center gap-1.5 rounded-full border px-3 py-1.5 text-xs font-medium transition-colors duration-200 ${
                  active
                    ? 'border-neutral-900 bg-neutral-900 text-white'
                    : 'border-neutral-200 bg-white text-neutral-600 hover:border-neutral-300 hover:bg-neutral-50'
                }`}
              >
                <Icon size={12} aria-hidden />
                {item.label}
                <span className={active ? 'text-neutral-300' : 'text-neutral-400'}>({item.count})</span>
              </button>
            )
          })}
        </div>
      </Card>

      {filtered.length === 0 ? (
        <Card className="py-12 text-center">
          <Settings2 className="mx-auto text-neutral-300" size={28} aria-hidden />
          <p className="mt-3 text-sm font-medium text-neutral-800">Không có chính sách phù hợp</p>
          <p className="mt-1 text-xs text-neutral-500">Thử đổi bộ lọc hoặc từ khóa tìm kiếm.</p>
        </Card>
      ) : (
        <div className="space-y-6">
          {grouped.map(([groupKey, items]) => {
            const meta = categoryMeta(groupKey)
            const Icon = meta.icon
            return (
              <section key={groupKey} className="space-y-3" aria-labelledby={`policy-group-${groupKey}`}>
                <div className="flex items-center gap-2 px-0.5">
                  <Icon size={14} className="text-neutral-500" aria-hidden />
                  <h2 id={`policy-group-${groupKey}`} className="text-xs font-semibold uppercase tracking-wide text-neutral-500">
                    {meta.label}
                  </h2>
                  <span className="text-[11px] text-neutral-400">{items.length}</span>
                </div>
                <div className="space-y-3">
                  {items.map((policy) => (
                    <PolicyRow
                      key={policy.policyId || policy.code}
                      policy={policy}
                      draft={drafts[policy.code] ?? ''}
                      dirty={dirtyCodes.has(policy.code)}
                      saving={savingCode === policy.code}
                      onDraftChange={(value) => updateDraft(policy.code, value)}
                      onSave={() => save(policy)}
                      onReset={() => resetDraft(policy)}
                    />
                  ))}
                </div>
              </section>
            )
          })}
        </div>
      )}
    </div>
  )
}

export default SystemPoliciesPage
