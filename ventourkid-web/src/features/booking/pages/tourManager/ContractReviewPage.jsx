import { useEffect, useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { CheckCircle2, ExternalLink, FileText, XCircle } from 'lucide-react'
import { useForm } from 'react-hook-form'
import { useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../../shared/components/ui/Button'
import Card from '../../../../shared/components/ui/Card'
import PageHeader from '../../../../shared/components/ui/PageHeader'
import StatusPill from '../../../../shared/components/ui/StatusPill'
import { approveContract, getContract, rejectContract } from '../../api/bookingApi'
import { rejectContractSchema } from '../../schemas/bookingSchemas'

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

  const handleApprove = async () => {
    setSubmitting(true)
    try {
      await approveContract(contractId)
      toast.success('Đã duyệt hợp đồng.')
      navigate(`/tour-manager/contracts/${contractId}/confirm`)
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
      toast.success('Đã từ chối hợp đồng.')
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
        title={`Hợp đồng #${contract.id.slice(0, 8)}`}
        actions={<StatusPill status={contract.status} />}
      />

      <div className="grid gap-6 lg:grid-cols-[1.4fr_1fr]">
        <Card padded={false}>
          <div className="flex items-center gap-3 border-b border-neutral-100 p-5">
            <span className="flex size-10 items-center justify-center rounded-full bg-neutral-100">
              <FileText size={16} className="text-neutral-600" />
            </span>
            <div>
              <p className="text-sm font-medium text-neutral-900">Hợp đồng đã ký</p>
              <p className="text-xs text-neutral-400">
                {contract.submittedAt ? `Gửi duyệt ngày ${new Date(contract.submittedAt).toLocaleDateString('vi-VN')}` : ''}
              </p>
            </div>
          </div>
          <div className="h-[420px] overflow-y-auto bg-neutral-50/60 p-5">
            {contract.content ? (
              <pre className="whitespace-pre-wrap text-sm text-neutral-700">{contract.content}</pre>
            ) : (
              <div className="flex h-full flex-col items-center justify-center gap-2 text-neutral-300">
                <FileText size={48} strokeWidth={1.2} />
                <p className="text-sm text-neutral-400">Chưa có nội dung hợp đồng</p>
              </div>
            )}
          </div>
          {contract.signedFileUrl && (
            <div className="border-t border-neutral-100 p-4">
              <a
                href={contract.signedFileUrl}
                target="_blank"
                rel="noreferrer"
                className="inline-flex items-center gap-1.5 text-sm font-medium text-neutral-900 underline underline-offset-2 hover:text-neutral-700"
              >
                Xem file đã ký (PDF) <ExternalLink size={13} />
              </a>
              <p className="mt-1 text-xs text-neutral-400">Đường dẫn có hiệu lực 15 phút kể từ khi tải trang này.</p>
            </div>
          )}
        </Card>

        <div className="space-y-4">
          <Card>
            <p className="text-sm font-semibold text-neutral-900">Kiểm tra điều kiện</p>
            <div className="mt-3 space-y-2 text-sm">
              <p className="flex items-center gap-2 text-neutral-700">
                <CheckCircle2 size={14} className="text-emerald-500" />
                Đề xuất đã được nhà trường chấp nhận
              </p>
              <p className="flex items-center gap-2 text-neutral-700">
                <CheckCircle2 size={14} className="text-emerald-500" />
                File hợp đồng hợp lệ, đầy đủ chữ ký
              </p>
            </div>
          </Card>

          {!rejecting ? (
            <Card>
              <div className="flex flex-col gap-2">
                <Button disabled={submitting} onClick={handleApprove}>
                  Duyệt hợp đồng
                </Button>
                <Button variant="outline" onClick={() => setRejecting(true)}>
                  Từ chối
                </Button>
              </div>
            </Card>
          ) : (
            <Card>
              <p className="flex items-center gap-2 text-sm font-semibold text-red-600">
                <XCircle size={15} /> Từ chối hợp đồng
              </p>
              <form noValidate onSubmit={handleSubmit(onReject)}>
                <label className="mt-3 block">
                  <span className="mb-1.5 block text-xs font-medium text-neutral-500">Lý do từ chối</span>
                  <textarea
                    rows={4}
                    className={`w-full rounded-xl border px-4 py-2.5 text-sm outline-none ${
                      errors.reason ? 'border-red-400' : 'border-neutral-200'
                    }`}
                    placeholder="Ví dụ: thiếu trang chữ ký của đại diện nhà trường, cần gửi lại bản đầy đủ."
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
