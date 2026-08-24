import { useMemo, useState } from 'react'
import { AlertTriangle, ListChecks, Plus } from 'lucide-react'
import { toast } from 'sonner'

import Button from '../../../shared/components/ui/Button'
import Card from '../../../shared/components/ui/Card'
import EmptyState from '../../../shared/components/ui/EmptyState'
import { createPrepTask, updatePrepTaskStatus } from '../api/operationPrepTaskApi'
import { PREP_TASK_CATEGORY_LABELS } from '../constants'
import { OP_PLAN_UI } from './opPlanUi'

function isOverdue(task, plannedDate) {
  if (!plannedDate || task.dueOffsetDays == null) return false
  if (task.status === 'DONE' || task.status === 'NOT_APPLICABLE') return false
  const due = new Date(plannedDate)
  due.setDate(due.getDate() - task.dueOffsetDays)
  return due < new Date(new Date().toDateString())
}

// Sửa/tick prep-task KHÔNG bị khoá theo plan.status (OperationPrepTaskServiceImpl — "tick đã xong
// hợp lý ngay cả khi plan đã READY"), khác các tab kia vốn chỉ sửa được khi status=PLANNING — nên
// tab này không dùng `canEdit` của cha, chỉ dựa vào quyền OPERATIONPLAN_MANAGE/APPROVE ở backend.
function TaskRow({ task, planId, plannedDate, reload }) {
  const overdue = isOverdue(task, plannedDate)
  const done = task.status === 'DONE'
  const notApplicable = task.status === 'NOT_APPLICABLE'

  const setStatus = async (status) => {
    try {
      await updatePrepTaskStatus(planId, task.id, { status })
      reload()
    } catch (error) {
      toast.error(error?.message || 'Cập nhật trạng thái không thành công.')
    }
  }

  return (
    <div className="flex items-start justify-between gap-3 border-b border-neutral-100 py-3 last:border-0">
      <div className="flex items-start gap-3">
        <input
          type="checkbox"
          checked={done}
          disabled={notApplicable}
          onChange={(e) => setStatus(e.target.checked ? 'DONE' : 'TODO')}
          className="mt-1 size-4"
        />
        <div>
          <p className={`text-sm font-medium ${done || notApplicable ? 'text-neutral-400 line-through' : 'text-neutral-900'}`}>
            {task.title}
            {task.quantity != null ? ` ×${task.quantity}` : ''}
          </p>
          {task.description && <p className="text-xs text-neutral-500">{task.description}</p>}
          <div className="mt-1 flex flex-wrap items-center gap-1.5">
            {task.category && (
              <span className="rounded-full bg-neutral-100 px-2 py-0.5 text-[11px] text-neutral-600">
                {PREP_TASK_CATEGORY_LABELS[task.category] || task.category}
              </span>
            )}
            {task.important && (
              <span className="rounded-full bg-red-50 px-2 py-0.5 text-[11px] font-medium text-red-600">Quan trọng</span>
            )}
            {task.source === 'SEEDED' && (
              <span className="rounded-full bg-blue-50 px-2 py-0.5 text-[11px] text-blue-600">Từ dịch vụ đã đặt</span>
            )}
            {overdue && (
              <span className="inline-flex items-center gap-1 rounded-full bg-red-50 px-2 py-0.5 text-[11px] font-medium text-red-600">
                <AlertTriangle size={10} /> Quá hạn
              </span>
            )}
          </div>
        </div>
      </div>
      {!notApplicable && (
        <button onClick={() => setStatus('NOT_APPLICABLE')} className="shrink-0 text-xs text-neutral-400 hover:text-neutral-700">
          Không cần
        </button>
      )}
      {notApplicable && (
        <button onClick={() => setStatus('TODO')} className="shrink-0 text-xs text-neutral-400 hover:text-neutral-700">
          Hoàn tác
        </button>
      )}
    </div>
  )
}

function PrepTasksTab({ plan, reload }) {
  const [showForm, setShowForm] = useState(false)
  const [form, setForm] = useState({ title: '', category: '', quantity: '', important: false, dueOffsetDays: '' })
  const [creating, setCreating] = useState(false)

  const stats = useMemo(() => {
    const tasks = plan.prepTasks || []
    const done = tasks.filter((t) => t.status === 'DONE' || t.status === 'NOT_APPLICABLE').length
    const overdue = tasks.filter((t) => isOverdue(t, plan.plannedDate)).length
    const importantPending = tasks.filter(
      (t) => t.important && t.status !== 'DONE' && t.status !== 'NOT_APPLICABLE',
    ).length
    return { total: tasks.length, done, overdue, importantPending, pct: tasks.length ? Math.round((done / tasks.length) * 100) : 0 }
  }, [plan.prepTasks, plan.plannedDate])

  const handleCreate = async () => {
    if (!form.title.trim()) return
    setCreating(true)
    try {
      await createPrepTask(plan.id, {
        title: form.title.trim(),
        category: form.category || null,
        quantity: form.quantity === '' ? null : Number(form.quantity),
        important: form.important,
        dueOffsetDays: form.dueOffsetDays === '' ? null : Number(form.dueOffsetDays),
      })
      toast.success('Đã thêm việc chuẩn bị.')
      setForm({ title: '', category: '', quantity: '', important: false, dueOffsetDays: '' })
      setShowForm(false)
      reload()
    } catch (error) {
      toast.error(error?.message || 'Thêm việc không thành công.')
    } finally {
      setCreating(false)
    }
  }

  return (
    <div className="space-y-4">
      {stats.total > 0 ? (
        <div className={`${OP_PLAN_UI.surface} p-4`}>
          <div className="flex flex-wrap items-end justify-between gap-3">
            <div>
              <p className={OP_PLAN_UI.label}>Tiến độ chuẩn bị</p>
              <p className="mt-1 text-2xl font-semibold tabular-nums text-slate-900">
                {stats.done}/{stats.total}
                <span className="ml-2 text-base font-normal text-slate-500">({stats.pct}%)</span>
              </p>
            </div>
            <div className="flex flex-wrap gap-2 text-xs">
              {stats.importantPending > 0 ? (
                <span className="rounded-full bg-amber-50 px-2.5 py-1 font-medium text-amber-800">
                  {stats.importantPending} việc quan trọng chưa xong
                </span>
              ) : null}
              {stats.overdue > 0 ? (
                <span className="inline-flex items-center gap-1 rounded-full bg-red-50 px-2.5 py-1 font-medium text-red-700">
                  <AlertTriangle size={12} />
                  {stats.overdue} quá hạn
                </span>
              ) : null}
            </div>
          </div>
          <div className="mt-3 h-2 overflow-hidden rounded-full bg-slate-100">
            <div
              className="h-full rounded-full bg-blue-600 transition-all duration-300"
              style={{ width: `${stats.pct}%` }}
            />
          </div>
        </div>
      ) : null}

      <div>
        {showForm ? (
            <Card className="grid gap-3 sm:grid-cols-2">
              <label className="text-xs text-neutral-500 sm:col-span-2">
                Tên việc
                <input
                  value={form.title}
                  onChange={(e) => setForm((f) => ({ ...f, title: e.target.value }))}
                  placeholder="VD: Đặt bữa phụ"
                  className="mt-1 w-full rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm"
                />
              </label>
              <label className="text-xs text-neutral-500">
                Loại
                <select
                  value={form.category}
                  onChange={(e) => setForm((f) => ({ ...f, category: e.target.value }))}
                  className="mt-1 w-full rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm"
                >
                  <option value="">— Chọn —</option>
                  {Object.entries(PREP_TASK_CATEGORY_LABELS).map(([value, label]) => (
                    <option key={value} value={value}>
                      {label}
                    </option>
                  ))}
                </select>
              </label>
              <label className="text-xs text-neutral-500">
                Số lượng
                <input
                  value={form.quantity}
                  onChange={(e) => setForm((f) => ({ ...f, quantity: e.target.value }))}
                  className="mt-1 w-full rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm"
                />
              </label>
              <label className="text-xs text-neutral-500">
                Hạn chót (số ngày trước chuyến đi)
                <input
                  value={form.dueOffsetDays}
                  onChange={(e) => setForm((f) => ({ ...f, dueOffsetDays: e.target.value }))}
                  className="mt-1 w-full rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm"
                />
              </label>
              <label className="flex items-center gap-2 text-xs text-neutral-500">
                <input
                  type="checkbox"
                  checked={form.important}
                  onChange={(e) => setForm((f) => ({ ...f, important: e.target.checked }))}
                />
                Việc quan trọng (bắt buộc xong trước khi khoá sẵn sàng)
              </label>
              <div className="flex gap-2 sm:col-span-2">
                <Button size="sm" onClick={handleCreate} disabled={!form.title.trim() || creating}>
                  Thêm
                </Button>
                <Button size="sm" variant="ghost" onClick={() => setShowForm(false)}>
                  Huỷ
                </Button>
              </div>
            </Card>
        ) : (
          <Button size="sm" icon={<Plus size={14} />} onClick={() => setShowForm(true)}>
            Thêm việc
          </Button>
        )}
      </div>

      {plan.prepTasks.length > 0 ? (
        <Card>
          {plan.prepTasks.map((task) => (
            <TaskRow key={task.id} task={task} planId={plan.id} plannedDate={plan.plannedDate} reload={reload} />
          ))}
        </Card>
      ) : (
        <EmptyState icon={ListChecks} title="Chưa có việc thêm tay" description="Sĩ số, phân xe, HDV, tọa độ và đồng thuận hệ thống tự kiểm trên Tổng quan. Thêm việc ở đây chỉ khi cần theo dõi ngoài các cổng đó." />
      )}
    </div>
  )
}

export default PrepTasksTab
