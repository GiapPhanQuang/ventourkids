import { useEffect, useState } from 'react'
import { CheckCircle2, Clock, FileDown, FileUp, RefreshCw } from 'lucide-react'
import { useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../../shared/components/ui/Button'
import Card from '../../../../shared/components/ui/Card'
import PageHeader from '../../../../shared/components/ui/PageHeader'
import StatusPill from '../../../../shared/components/ui/StatusPill'
import BookingSummaryHeader from '../../components/BookingSummaryHeader'
import {
  attachSignedFile,
  createContractDraft,
  exportContractDoc,
  getActiveProposal,
  getBooking,
  getContractForVersion,
  submitContractReview,
  updateContractClauses,
} from '../../api/bookingApi'

const MAX_SIZE_BYTES = 10 * 1024 * 1024

/**
 * Luồng hợp đồng mới (ADR-ALT-02/03) — duyệt NỘI DUNG trước khi ký:
 * 1. Tạo từ mẫu chuẩn (snapshot điều khoản + tự merge số liệu từ đề xuất)
 * 2. Gửi duyệt — khớp mẫu + dưới ngưỡng + kênh ONLINE → tự duyệt; ngược lại chờ Quản lý
 * 3. Xuất Word bản ĐÃ DUYỆT, in, ký + đóng dấu với trường, đính bản scan (PDF)
 * 4. Hoàn tất — kênh OFFLINE: bản ký = trường chấp nhận đề xuất
 */
function UploadContractPage() {
  const { id: bookingId } = useParams()
  const navigate = useNavigate()
  const [booking, setBooking] = useState(null)
  const [bookingVersionId, setBookingVersionId] = useState(null)
  const [contract, setContract] = useState(null)
  const [clauseDrafts, setClauseDrafts] = useState(null) // [{heading, body, editable, required}] — bản đang sửa tay
  const [busy, setBusy] = useState(false)
  const [file, setFile] = useState(null)
  const [fileError, setFileError] = useState('')

  const applyContract = (data) => {
    setContract(data)
    setClauseDrafts(data?.clauses ? data.clauses.map((c) => ({ ...c })) : null)
  }

  const reload = () => {
    getBooking(bookingId).then(setBooking).catch(() => setBooking(null))
    getActiveProposal(bookingId)
      .then((proposal) => {
        setBookingVersionId(proposal.id)
        getContractForVersion(proposal.id).then(applyContract).catch(() => applyContract(null))
      })
      .catch((err) => toast.error(err?.message || 'Không tìm thấy đề xuất của booking này.'))
  }

  useEffect(reload, [bookingId])

  const handleCreateDraft = async () => {
    setBusy(true)
    try {
      const created = await createContractDraft(bookingVersionId, {})
      applyContract(created)
      toast.success('Đã tạo hợp đồng từ mẫu chuẩn. Kiểm tra nội dung rồi gửi duyệt.')
    } catch (err) {
      toast.error(err?.message || 'Không thể tạo hợp đồng.')
    } finally {
      setBusy(false)
    }
  }

  const clausesDirty =
    clauseDrafts && contract?.clauses
      ? clauseDrafts.some((c, i) => c.body !== contract.clauses[i]?.body)
      : false

  const handleSaveClauses = async () => {
    setBusy(true)
    try {
      const updated = await updateContractClauses(contract.id, clauseDrafts.map((c) => c.body))
      applyContract(updated)
      toast.success('Đã lưu thay đổi nội dung hợp đồng.')
    } catch (err) {
      toast.error(err?.message || 'Không thể lưu thay đổi.')
    } finally {
      setBusy(false)
    }
  }

  const handleSubmitReview = async () => {
    setBusy(true)
    try {
      const updated = await submitContractReview(contract.id)
      applyContract(updated)
      if (updated.status === 'APPROVED_FOR_SIGNING') {
        toast.success('Hợp đồng khớp mẫu chuẩn — duyệt tự động. Xuất Word để in và ký với trường.')
      } else {
        toast.info('Hợp đồng cần Quản lý chuyến tham quan duyệt nội dung trước khi ký.')
      }
    } catch (err) {
      toast.error(err?.message || 'Không thể gửi duyệt.')
    } finally {
      setBusy(false)
    }
  }

  const handleFileChange = (event) => {
    const selected = event.target.files?.[0]
    if (!selected) return
    if (selected.type !== 'application/pdf' || selected.size > MAX_SIZE_BYTES) {
      setFileError('Chỉ chấp nhận file PDF, tối đa 10MB.')
      setFile(null)
      return
    }
    setFileError('')
    setFile(selected)
  }

  const handleAttach = async () => {
    setBusy(true)
    try {
      const updated = await attachSignedFile(contract.id, file)
      applyContract(updated)
      toast.success('Đã đính kèm bản hợp đồng đã ký.')
      navigate(`/sales/contracts/${updated.id}/submit`)
    } catch (err) {
      toast.error(err?.message || 'Đính kèm file thất bại.')
    } finally {
      setBusy(false)
    }
  }

  const status = contract?.status

  return (
    <>
      <PageHeader
        crumbs={[
          { label: 'Danh sách booking', to: '/sales/bookings' },
          { label: bookingId, to: `/sales/bookings/${bookingId}` },
          { label: 'Hợp đồng' },
        ]}
        title="Hợp đồng chuyến tham quan"
        description="Tạo từ mẫu chuẩn → gửi duyệt nội dung → xuất Word, ký với trường → đính bản scan."
        onRefresh={reload}
        actions={contract ? <StatusPill status={contract.status} /> : null}
      />

      <BookingSummaryHeader booking={booking} />

      {/* Bước 1 — Nội dung từ mẫu chuẩn */}
      <Card className="max-w-2xl">
        <p className="text-sm font-semibold text-neutral-900">Bước 1 — Nội dung hợp đồng (mẫu chuẩn)</p>
        {!contract ? (
          <>
            <p className="mt-1 text-xs text-neutral-400">
              Hợp đồng sinh từ mẫu chuẩn của công ty, số liệu tự điền từ đề xuất — không cần soạn tay.
            </p>
            <div className="mt-3">
              <Button disabled={!bookingVersionId || busy} onClick={handleCreateDraft}>
                Tạo hợp đồng từ mẫu chuẩn
              </Button>
            </div>
          </>
        ) : (
          <>
            {contract.rejectionReason && status === 'DRAFT' ? (
              <p className="mt-2 rounded-xl bg-red-50 px-4 py-2.5 text-sm text-red-600">
                Quản lý đã từ chối bản trước: {contract.rejectionReason}
              </p>
            ) : null}

            <div className="mt-3">
              <Button variant="outline" size="sm" icon={<FileDown size={14} />} onClick={() => exportContractDoc(contract.id)}>
                Xuất file Word để xem/in nháp
              </Button>
              <p className="mt-1.5 text-xs text-neutral-400">
                Muốn xem định dạng đẹp thì tải Word về xem — bản chính thức để ký chỉ xuất lại sau khi đã duyệt (Bước 3).
              </p>
            </div>

            {status === 'DRAFT' && clauseDrafts ? (
              <div className="mt-4 space-y-3">
                {clauseDrafts.map((clause, i) => (
                  <div key={i} className="rounded-xl border border-neutral-200 p-3">
                    <div className="flex items-center justify-between gap-2">
                      <p className="text-xs font-semibold uppercase tracking-wide text-neutral-500">
                        Điều {i + 1}. {clause.heading}
                      </p>
                      {!clause.editable ? (
                        <span className="rounded-full bg-neutral-100 px-2 py-0.5 text-[10px] font-medium text-neutral-500">
                          Mẫu chuẩn — không sửa
                        </span>
                      ) : null}
                    </div>
                    <textarea
                      rows={3}
                      readOnly={!clause.editable}
                      value={clause.body}
                      onChange={(e) =>
                        setClauseDrafts((prev) => prev.map((c, idx) => (idx === i ? { ...c, body: e.target.value } : c)))
                      }
                      className={`mt-2 w-full rounded-lg border px-2.5 py-1.5 text-sm outline-none ${
                        clause.editable ? 'border-neutral-200' : 'cursor-not-allowed border-transparent bg-neutral-50 text-neutral-500'
                      }`}
                    />
                  </div>
                ))}
                <Button disabled={!clausesDirty || busy} onClick={handleSaveClauses}>
                  Lưu thay đổi
                </Button>
              </div>
            ) : (
              <pre className="mt-3 max-h-80 overflow-y-auto whitespace-pre-wrap rounded-xl border border-neutral-200 bg-neutral-50/60 p-4 text-sm text-neutral-700">
                {contract.content}
              </pre>
            )}
          </>
        )}
      </Card>

      {/* Bước 2 — Gửi duyệt nội dung */}
      {contract ? (
        <Card className="mt-6 max-w-2xl">
          <p className="text-sm font-semibold text-neutral-900">Bước 2 — Duyệt nội dung (trước khi ký)</p>
          {status === 'DRAFT' ? (
            <>
              <p className="mt-1 text-xs text-neutral-400">
                Hợp đồng khớp mẫu chuẩn và dưới ngưỡng giá trị sẽ được duyệt tự động; hợp đồng của trường
                chưa dùng hệ thống luôn cần Quản lý duyệt.
              </p>
              <div className="mt-3">
                <Button disabled={busy} onClick={handleSubmitReview}>
                  Gửi duyệt
                </Button>
              </div>
            </>
          ) : status === 'PENDING_REVIEW' ? (
            <div className="mt-2 flex items-center justify-between gap-3 rounded-xl bg-amber-50 px-4 py-3">
              <p className="flex items-center gap-2 text-sm text-amber-700">
                <Clock size={15} /> Đang chờ Quản lý chuyến tham quan duyệt nội dung.
              </p>
              <Button variant="ghost" size="sm" icon={<RefreshCw size={13} />} onClick={reload}>
                Kiểm tra lại
              </Button>
            </div>
          ) : (
            <p className="mt-2 flex items-center gap-2 text-sm text-emerald-600">
              <CheckCircle2 size={15} /> Nội dung đã được duyệt — được phép in và ký.
            </p>
          )}
        </Card>
      ) : null}

      {/* Bước 3 — Ký & đính bản scan */}
      {contract && (status === 'APPROVED_FOR_SIGNING' || status === 'SIGNED') ? (
        <Card className="mt-6 max-w-2xl">
          <p className="text-sm font-semibold text-neutral-900">Bước 3 — In, ký với trường & đính bản scan</p>
          <div className="mt-3">
            <Button variant="outline" icon={<FileDown size={14} />} onClick={() => exportContractDoc(contract.id)}>
              Xuất file Word (bản đã duyệt)
            </Button>
            <p className="mt-1.5 text-xs text-neutral-400">
              Mở bằng Word, điền số hợp đồng, in ra ký + đóng dấu với nhà trường, scan lại thành PDF.
            </p>
          </div>

          {status === 'APPROVED_FOR_SIGNING' ? (
            <>
              <label className="mt-4 flex cursor-pointer flex-col items-center justify-center rounded-xl border-2 border-dashed border-neutral-200 px-6 py-10 text-center hover:bg-neutral-50/60">
                <span className="mb-3 flex size-12 items-center justify-center rounded-full bg-neutral-100">
                  <FileUp size={20} className="text-neutral-500" />
                </span>
                <p className="text-sm font-medium text-neutral-800">{file ? file.name : 'Bấm để chọn bản scan PDF đã ký'}</p>
                <p className="mt-1 text-xs text-neutral-400">tối đa 10MB</p>
                <input hidden type="file" accept="application/pdf" onChange={handleFileChange} />
              </label>
              {fileError && <p className="mt-2 text-xs text-red-500">{fileError}</p>}
              <div className="mt-4 flex gap-2">
                <Button disabled={!file || busy} onClick={handleAttach}>
                  Đính kèm & tiếp tục
                </Button>
                <Button to={`/sales/bookings/${bookingId}`} variant="ghost">
                  Quay lại
                </Button>
              </div>
            </>
          ) : (
            <div className="mt-4 flex items-center justify-between gap-3 rounded-xl bg-emerald-50 px-4 py-3">
              <p className="flex items-center gap-2 text-sm text-emerald-700">
                <CheckCircle2 size={15} /> Bản ký đã đính kèm — sang bước hoàn tất.
              </p>
              <Button to={`/sales/contracts/${contract.id}/submit`} size="sm">
                Hoàn tất & xác nhận
              </Button>
            </div>
          )}
        </Card>
      ) : null}
    </>
  )
}

export default UploadContractPage
