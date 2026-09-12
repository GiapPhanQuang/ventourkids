import { useCallback, useEffect, useMemo, useState } from 'react'
import { Star } from 'lucide-react'
import { toast } from 'sonner'

import Button from '../../../../shared/components/ui/Button'
import Card from '../../../../shared/components/ui/Card'
import {
  getTourClosingChecklist,
  submitClosingFeedback,
} from '../../../operation-plan/api/tourClosingApi'

/**
 * SchoolRep post-tour feedback (BR-107) — only when booking/plan is COMPLETED.
 */
function PostTourFeedbackPanel({ planId, bookingStatus }) {
  const [checklist, setChecklist] = useState(null)
  const [loading, setLoading] = useState(true)
  const [rating, setRating] = useState(5)
  const [comment, setComment] = useState('')
  const [submitting, setSubmitting] = useState(false)

  const canSubmit = bookingStatus === 'COMPLETED'

  const load = useCallback(() => {
    if (!planId || bookingStatus !== 'COMPLETED') {
      setChecklist(null)
      setLoading(false)
      return
    }
    setLoading(true)
    getTourClosingChecklist(planId)
      .then((data) => {
        setChecklist(data)
        const mine = (data?.feedbacks || []).find((f) => f.actorRole === 'SCHOOL_REPRESENTATIVE')
        if (mine) {
          setRating(Number(mine.rating) || 5)
          setComment(mine.comment || '')
        }
      })
      .catch((error) => toast.error(error?.message || 'Không tải được checklist đóng tour.'))
      .finally(() => setLoading(false))
  }, [planId, bookingStatus])

  useEffect(() => {
    load()
  }, [load])

  const myFeedback = useMemo(
    () => (checklist?.feedbacks || []).find((f) => f.actorRole === 'SCHOOL_REPRESENTATIVE'),
    [checklist],
  )

  const handleSubmit = async (event) => {
    event.preventDefault()
    if (!planId || !canSubmit) return
    setSubmitting(true)
    try {
      const updated = await submitClosingFeedback(planId, {
        rating,
        comment: comment.trim(),
        targetType: 'TOUR',
      })
      setChecklist(updated)
      toast.success(myFeedback ? 'Đã cập nhật đánh giá sau tour.' : 'Đã gửi đánh giá sau tour.')
    } catch (error) {
      toast.error(error?.message || 'Không gửi được feedback.')
    } finally {
      setSubmitting(false)
    }
  }

  if (loading) {
    return (
      <Card>
        <p className="text-sm text-neutral-500">Đang tải form đánh giá…</p>
      </Card>
    )
  }

  if (!planId) {
    return (
      <Card>
        <p className="text-sm text-neutral-500">
          Chưa có kế hoạch vận hành gắn với booking này — không thể gửi đánh giá.
        </p>
      </Card>
    )
  }

  if (!canSubmit) {
    return (
      <Card>
        <p className="text-sm text-amber-800">
          Đánh giá sau tour chỉ mở khi chuyến đã <strong>hoàn tất (COMPLETED)</strong>.
        </p>
      </Card>
    )
  }

  return (
    <div className="space-y-4">
      <Card>
        <h3 className="text-sm font-semibold text-neutral-900">Đánh giá sau tour</h3>
        <p className="mt-1 text-xs text-neutral-500">
          Gửi nhận xét cho VentourKids sau khi chuyến tham quan kết thúc. Bạn có thể cập nhật lại
          nếu cần.
        </p>
        <form className="mt-4 space-y-4" onSubmit={handleSubmit}>
          <div>
            <p className="mb-2 text-xs font-medium uppercase tracking-wide text-neutral-400">Mức hài lòng</p>
            <div className="flex flex-wrap gap-2">
              {[1, 2, 3, 4, 5].map((value) => (
                <button
                  key={value}
                  type="button"
                  onClick={() => setRating(value)}
                  className={`inline-flex items-center gap-1 rounded-lg border px-3 py-2 text-sm transition ${
                    rating === value
                      ? 'border-amber-400 bg-amber-50 text-amber-900'
                      : 'border-neutral-200 text-neutral-600 hover:border-neutral-300'
                  }`}
                >
                  <Star size={14} className={rating >= value ? 'fill-amber-400 text-amber-400' : ''} />
                  {value}
                </button>
              ))}
            </div>
          </div>
          <div>
            <label className="mb-1 block text-xs font-medium uppercase tracking-wide text-neutral-400" htmlFor="post-tour-comment">
              Nhận xét
            </label>
            <textarea
              id="post-tour-comment"
              value={comment}
              onChange={(e) => setComment(e.target.value)}
              rows={4}
              maxLength={2000}
              placeholder="Chất lượng tổ chức, hướng dẫn viên, an toàn…"
              className="w-full rounded-lg border border-neutral-200 px-3 py-2 text-sm text-neutral-800 outline-none focus:border-neutral-400"
            />
          </div>
          <Button type="submit" size="sm" disabled={submitting}>
            {submitting ? 'Đang gửi…' : myFeedback ? 'Cập nhật đánh giá' : 'Gửi đánh giá'}
          </Button>
        </form>
      </Card>

      {(checklist?.feedbacks || []).length > 0 ? (
        <Card>
          <h4 className="mb-2 text-sm font-semibold">Feedback đã ghi nhận</h4>
          <ul className="space-y-2 text-sm">
            {(checklist.feedbacks || []).map((f) => (
              <li key={f.id || `${f.actorRole}-${f.submittedAt}`} className="rounded-lg border border-neutral-200 px-3 py-2">
                <div className="font-medium">
                  {f.actorRole === 'SCHOOL_REPRESENTATIVE'
                    ? 'Đại diện trường'
                    : f.actorRole === 'PARENT'
                      ? 'Phụ huynh'
                      : f.actorRole === 'TEACHER' || f.actorRole === 'HOMEROOM_TEACHER'
                        ? 'Giáo viên'
                        : f.actorRole}{' '}
                  · {f.rating}/5
                </div>
                <div className="text-xs text-neutral-600">{f.comment || '—'}</div>
              </li>
            ))}
          </ul>
        </Card>
      ) : null}
    </div>
  )
}

export default PostTourFeedbackPanel
