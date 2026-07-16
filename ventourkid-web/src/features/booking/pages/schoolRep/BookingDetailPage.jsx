import { useEffect, useState } from 'react'
import { Calendar, ExternalLink, FileText, Users } from 'lucide-react'
import { useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../../shared/components/ui/Button'
import Card from '../../../../shared/components/ui/Card'
import EmptyState from '../../../../shared/components/ui/EmptyState'
import PageHeader from '../../../../shared/components/ui/PageHeader'
import StatusPill from '../../../../shared/components/ui/StatusPill'
import Tabs from '../../../../shared/components/ui/Tabs'
import ProposalVersionsCard from '../../components/ProposalVersionsCard'
import { getBooking, getBookingHistory, getContractForVersion, listProposalVersions } from '../../api/bookingApi'
import { bookingStatusLabel } from '../../constants'

const TABS = ['Thông tin', 'Đề xuất', 'Hợp đồng', 'Lịch sử']

function BookingDetailPage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const [booking, setBooking] = useState(null)
  const [versions, setVersions] = useState([])
  const [contract, setContract] = useState(null)
  const [history, setHistory] = useState([])
  const [tab, setTab] = useState(TABS[0])

  useEffect(() => {
    getBooking(id).then(setBooking).catch((error) => toast.error(error?.message))
    listProposalVersions(id)
      .then((vs) => {
        setVersions(vs)
        // Hợp đồng gắn với bản đề xuất đã được chấp nhận (hoặc bản mới nhất) — nhà trường xem lại bản đã ký.
        const contractVersion = vs.find((v) => v.status === 'ACCEPTED') || vs[0]
        if (contractVersion) {
          getContractForVersion(contractVersion.id).then(setContract).catch(() => setContract(null))
        }
      })
      .catch(() => setVersions([]))
    getBookingHistory(id).then(setHistory).catch(() => setHistory([]))
  }, [id])

  if (!booking) return null

  const canReviewProposal = booking.status === 'PROPOSAL_SENT'

  return (
    <>
      <PageHeader
        crumbs={[{ label: 'Danh sách booking', to: '/school-rep/bookings' }, { label: booking.id }]}
        title={booking.tourPackageId ?? 'Booking chưa gắn gói chuyến tham quan'}
        description={`${booking.id} · ${booking.expectedStudentCount} học sinh · Ngày chuyến tham quan dự kiến ${booking.desiredTourDate}`}
        actions={<StatusPill status={booking.status} />}
      />

      <Tabs tabs={TABS} active={tab} onChange={setTab} />

      <div className="mt-6">
        {tab === 'Thông tin' && (
          <div className="grid gap-4 sm:grid-cols-2">
            <Card>
              <p className="flex items-center gap-2 text-xs font-medium uppercase tracking-wide text-neutral-400">
                <Calendar size={13} /> Thông tin chuyến tham quan
              </p>
              <div className="mt-3 space-y-2 text-sm text-neutral-700">
                <p>
                  Ngày chuyến tham quan dự kiến: <span className="font-medium">{booking.desiredTourDate}</span>
                </p>
                <p>
                  Khối lớp: <span className="font-medium">{booking.targetGrade}</span>
                </p>
              </div>
            </Card>
            <Card>
              <p className="flex items-center gap-2 text-xs font-medium uppercase tracking-wide text-neutral-400">
                <Users size={13} /> Số lượng
              </p>
              <div className="mt-3 space-y-2 text-sm text-neutral-700">
                <p>
                  Số học sinh dự kiến: <span className="font-medium">{booking.expectedStudentCount}</span>
                </p>
              </div>
            </Card>
          </div>
        )}

        {tab === 'Đề xuất' && (
          <div className="space-y-4">
            {canReviewProposal ? (
              <Card>
                <div className="flex flex-wrap items-center justify-between gap-3">
                  <div>
                    <p className="text-sm font-semibold text-neutral-900">Có đề xuất mới cần phản hồi</p>
                    <p className="mt-1 text-xs text-neutral-400">
                      Xem chi tiết đề xuất và chấp nhận hoặc từ chối để Sales tiếp tục.
                    </p>
                  </div>
                  <Button to={`/school-rep/bookings/${booking.id}/proposal`}>Xem & phản hồi</Button>
                </div>
              </Card>
            ) : null}

            {versions.length ? (
              <ProposalVersionsCard versions={versions} />
            ) : (
              <Card>
                <EmptyState
                  icon={FileText}
                  title="Chưa có đề xuất nào"
                  description="Nhân viên kinh doanh sẽ gửi đề xuất/báo giá sau khi hoàn tất tư vấn với trường."
                />
              </Card>
            )}
          </div>
        )}

        {tab === 'Hợp đồng' && (
          <Card>
            {contract ? (
              <div className="space-y-4">
                <div className="flex items-center justify-between">
                  <div>
                    <p className="text-sm font-semibold text-neutral-900">Hợp đồng #{contract.id.slice(0, 8)}</p>
                    <p className="mt-1 text-xs text-neutral-400">
                      {contract.signedDocumentId ? 'Đã đính kèm bản đã ký' : 'Chưa đính kèm bản đã ký'}
                    </p>
                  </div>
                  <StatusPill status={contract.status} />
                </div>
                {contract.content ? (
                  <pre className="max-h-80 overflow-y-auto whitespace-pre-wrap rounded-xl border border-neutral-200 bg-neutral-50/60 p-4 text-sm text-neutral-700">
                    {contract.content}
                  </pre>
                ) : null}
                {contract.signedFileUrl ? (
                  <div>
                    <a
                      href={contract.signedFileUrl}
                      target="_blank"
                      rel="noreferrer"
                      className="inline-flex items-center gap-1.5 text-sm font-medium text-neutral-900 underline underline-offset-2 hover:text-neutral-700"
                    >
                      Xem bản hợp đồng đã ký (PDF) <ExternalLink size={13} />
                    </a>
                    <p className="mt-1 text-xs text-neutral-400">Đường dẫn có hiệu lực 15 phút kể từ khi tải trang này.</p>
                  </div>
                ) : null}
              </div>
            ) : (
              <EmptyState
                icon={FileText}
                title="Chưa có hợp đồng"
                description="Hợp đồng sẽ xuất hiện ở đây sau khi nhân viên kinh doanh soạn và đính kèm bản đã ký."
              />
            )}
          </Card>
        )}

        {tab === 'Lịch sử' && (
          <Card padded={false}>
            {history.length === 0 ? (
              <div className="p-5 text-sm text-neutral-500">Chưa có lịch sử thay đổi trạng thái.</div>
            ) : (
              <div className="divide-y divide-neutral-100 text-sm">
                {history.map((h) => (
                  <div key={h.id} className="flex items-center justify-between px-5 py-3.5">
                    <span className="text-neutral-700">
                      {h.fromStatus
                        ? `${bookingStatusLabel(h.fromStatus)} → ${bookingStatusLabel(h.toStatus)}`
                        : `Tạo mới → ${bookingStatusLabel(h.toStatus)}`}
                    </span>
                    <span className="text-xs text-neutral-400">{new Date(h.occurredAt).toLocaleString('vi-VN')}</span>
                  </div>
                ))}
              </div>
            )}
          </Card>
        )}
      </div>

      <div className="mt-6">
        <Button variant="ghost" onClick={() => navigate('/school-rep/bookings')}>
          Quay lại danh sách
        </Button>
      </div>
    </>
  )
}

export default BookingDetailPage
