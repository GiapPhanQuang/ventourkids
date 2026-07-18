import { useEffect, useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { AlertTriangle, CheckCircle2, FileText, XCircle } from 'lucide-react'
import { useForm } from 'react-hook-form'
import { useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../../shared/components/ui/Button'
import Card from '../../../../shared/components/ui/Card'
import PageHeader from '../../../../shared/components/ui/PageHeader'
import StatusPill from '../../../../shared/components/ui/StatusPill'
import { approveContract, getContract, rejectContract } from '../../api/bookingApi'
import { rejectContractSchema } from '../../schemas/bookingSchemas'

/**
 * Duyệt NỘI DUNG hợp đồng TRƯỚC khi in/ký (ADR-ALT-02) — chưa có bản scan ở bước này.
 * Điều khoản lệch mẫu chuẩn được highlight (deviatedClauseIndexes từ backend).
 * Duyệt → sale được phép in/ký; Từ chối → về DRAFT kèm lý do để sale sửa tiếp.
 */
function ContractReviewPage() {
  const { id: contractId } = useParams()
  const navigate = useNavigate()
  const [contract, setContract] = useState(null)
  const [rejecting, setRejecting] = useState(false)
  const [submitting, setSubmitting] = useState(false)
  const {
    register,
    handleSubmit,
    formState: { errors },
  } = useForm({ resolver: zodResolver(rejectContractSchema), defaultValues: { reason: '' } })

  useEffect(() => {
    getContract(contractId).then(setContract).catch((error) => toast.error(error?.message))
  }, [contractId])

  if (!contract) return null

  const deviated = new Set(contract.deviatedClauseIndexes || [])
  const structureDeviated = deviated.has(-1) // hợp đồng tự soạn hoặc lệch cấu trúc điều khoản

  const handleApprove = async () => {
    setSubmitting(true)
    try {
      await approveContract(contractId)
      toast.success('Đã duyệt nội dung — nhân viên kinh doanh được phép in và ký với trường.')
      navigate('/tour-manager/contracts')
    } catch (error) {
      toast.error(error?.message || 'Duyệt hợp đồng thất bại.')
    } finally {
      setSubmitting(false)
    }
  }

  const onReject = async (values) => {
    setSubmitting(true)
    try {
      await rejectContract(contractId, values.reason)
      toast.success('Đã từ chối — hợp đồng quay về bản nháp để nhân viên kinh doanh sửa.')
      navigate('/tour-manager/contracts')
    } catch (error) {
      toast.error(error?.message || 'Không thể từ chối hợp đồng.')
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <>
      <PageHeader
        crumbs={[{ label: 'Hợp đồng chờ duyệt', to: '/tour-manager/contracts' }, { label: contract.id }]}
        title={`Duyệt nội dung hợp đồng #${contract.id.slice(0, 8)}`}
        description="Duyệt trước khi in/ký — bản này chưa có chữ ký của trường."
        actions={<StatusPill status={contract.status} />}
      />

      <div className="grid gap-6 lg:grid-cols-[1.4fr_1fr]">
        <Card padded={false}>
          <div className="flex items-center gap-3 border-b border-neutral-100 p-5">
            <span className="flex size-10 items-center justify-center rounded-full bg-neutral-100">
              <FileText size={16} className="text-neutral-600" />
            </span>
            <div>
              <p className="text-sm font-medium text-neutral-900">Nội dung hợp đồng</p>
              <p className="text-xs text-neutral-400">
                {contract.submittedAt ? `Gửi duyệt ngày ${new Date(contract.submittedAt).toLocaleDateString('vi-VN')}` : ''}
                {contract.templateVersion ? ` · Mẫu chuẩn v${contract.templateVersion}` : ' · Hợp đồng tự soạn'}
              </p>
            </div>
          </div>
          <div className="max-h-[480px] overflow-y-auto bg-neutral-50/60 p-5">
            {contract.clauses?.length ? (
              <div className="space-y-3">
                {contract.clauses.map((clause, index) => (
                  <div
                    key={clause.sortOrder}
                    className={`rounded-xl border p-4 ${
                      deviated.has(index)
                        ? 'border-amber-300 bg-amber-50/70'
                        : 'border-neutral-200 bg-white'
                    }`}
                  >
                    <p className="flex items-center gap-2 text-sm font-semibold text-neutral-900">
                      ĐIỀU {index + 1}. {clause.heading}
                      {deviated.has(index) ? (
                        <span className="inline-flex items-center gap-1 rounded-full bg-amber-100 px-2 py-0.5 text-[11px] font-medium text-amber-700">
                          <AlertTriangle size={11} /> Khác mẫu chuẩn
                        </span>
                      ) : null}
                    </p>
                    <p className="mt-1.5 whitespace-pre-wrap text-sm text-neutral-700">{clause.body}</p>
                  </div>
                ))}
              </div>
            ) : contract.content ? (
              <pre className="whitespace-pre-wrap text-sm text-neutral-700">{contract.content}</pre>
            ) : (
              <p className="text-sm text-neutral-400">Chưa có nội dung.</p>
            )}
          </div>
        </Card>

        <div className="space-y-4">
          <Card>
            <p className="text-sm font-semibold text-neutral-900">Lý do cần duyệt</p>
            <div className="mt-3 space-y-2 text-sm text-neutral-700">
              {structureDeviated ? (
                <p className="flex items-center gap-2">
                  <AlertTriangle size={14} className="shrink-0 text-amber-500" />
                  Hợp đồng tự soạn hoặc lệch cấu trúc mẫu chuẩn
                </p>
              ) : deviated.size > 0 ? (
                <p className="flex items-center gap-2">
                  <AlertTriangle size={14} className="shrink-0 text-amber-500" />
                  {deviated.size} điều khoản khác mẫu chuẩn (đã highlight)
                </p>
              ) : (
                <p className="flex items-center gap-2">
                  <CheckCircle2 size={14} className="shrink-0 text-emerald-500" />
                  Nội dung khớp mẫu chuẩn — cần duyệt vì vượt ngưỡng giá trị hoặc trường chưa dùng hệ thống
                </p>
              )}
            </div>
          </Card>

          {!rejecting ? (
            <Card>
              <div className="flex flex-col gap-2">
                <Button disabled={submitting} onClick={handleApprove}>
                  Duyệt — cho phép in & ký
                </Button>
                <Button variant="outline" onClick={() => setRejecting(true)}>
                  Từ chối
                </Button>
              </div>
            </Card>
          ) : (
            <Card>
              <p className="flex items-center gap-2 text-sm font-semibold text-red-600">
                <XCircle size={15} /> Từ chối nội dung hợp đồng
              </p>
              <form noValidate onSubmit={handleSubmit(onReject)}>
                <label className="mt-3 block">
                  <span className="mb-1.5 block text-xs font-medium text-neutral-500">Lý do từ chối</span>
                  <textarea
                    rows={4}
                    className={`w-full rounded-xl border px-4 py-2.5 text-sm outline-none ${
                      errors.reason ? 'border-red-400' : 'border-neutral-200'
                    }`}
                    placeholder="Ví dụ: điều khoản thanh toán lệch chính sách công ty, cần chỉnh lại mức đặt cọc."
                    {...register('reason')}
                  />
                  {errors.reason && <p className="mt-1 text-xs text-red-500">{errors.reason.message}</p>}
                </label>
                <div className="mt-4 flex gap-2">
                  <Button type="submit" variant="danger" disabled={submitting}>
                    Gửi từ chối cho nhân viên kinh doanh
                  </Button>
                  <Button type="button" variant="ghost" onClick={() => setRejecting(false)}>
                    Huỷ
                  </Button>
                </div>
              </form>
            </Card>
          )}
        </div>
      </div>
    </>
  )
}

export default ContractReviewPage
