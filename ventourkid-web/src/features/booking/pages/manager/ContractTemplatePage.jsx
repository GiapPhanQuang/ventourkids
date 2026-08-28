import { useEffect, useState } from 'react'
import { FileText, History, RefreshCw, Save } from 'lucide-react'
import { toast } from 'sonner'

import Button from '../../../../shared/components/ui/Button'
import Card from '../../../../shared/components/ui/Card'
import InlineSpinner from '../../../../shared/components/ui/InlineSpinner'
import PageHeader from '../../../../shared/components/ui/PageHeader'
import ContractRichTextEditor from '../../components/ContractRichTextEditor'
import {
  listContractTemplates,
  getActiveContractTemplate,
  getCanonicalContractTemplate,
  publishContractTemplate,
} from '../../api/bookingApi'

export default function ContractTemplatePage() {
  const [name, setName] = useState('Hợp đồng dịch vụ tổ chức chuyến tham quan')
  const [content, setContent] = useState('')
  const [templates, setTemplates] = useState([])
  const [loading, setLoading] = useState(true)
  const [saving, setSaving] = useState(false)
  const [loadingCanonical, setLoadingCanonical] = useState(false)

  const reload = async () => {
    setLoading(true)
    try {
      const [active, history] = await Promise.all([getActiveContractTemplate(), listContractTemplates()])
      setTemplates(history)
      if (active) {
        setName(active.name)
        setContent(active.content || '')
      }
    } catch (error) {
      toast.error(error?.message || 'Không tải được mẫu hợp đồng.')
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    reload()
  }, [])

  const loadCanonical = async () => {
    setLoadingCanonical(true)
    try {
      const draft = await getCanonicalContractTemplate()
      setName(draft.name || name)
      setContent(draft.content || '')
      toast.success('Đã nạp bản chuẩn (Điều 12 mới). Kiểm tra rồi phát hành phiên bản mới.')
    } catch (error) {
      toast.error(error?.message || 'Không nạp được bản chuẩn.')
    } finally {
      setLoadingCanonical(false)
    }
  }

  const publish = async () => {
    if (!name.trim() || !content.trim()) {
      toast.warning('Nhập tên và nội dung mẫu hợp đồng trước khi lưu.')
      return
    }
    setSaving(true)
    try {
      const saved = await publishContractTemplate({ name: name.trim(), content })
      toast.success(`Đã phát hành mẫu hợp đồng phiên bản ${saved.version}.`)
      await reload()
    } catch (error) {
      toast.error(error?.message || 'Không thể lưu mẫu hợp đồng.')
    } finally {
      setSaving(false)
    }
  }

  return (
    <>
      <PageHeader
        crumbs={[{ label: 'Quản lý tour' }, { label: 'Mẫu hợp đồng' }]}
        title="Mẫu hợp đồng"
        description="Soạn điều khoản chuẩn; khi phát hành, mẫu hiện tại được lưu thành phiên bản mới và dùng cho các hợp đồng tạo sau đó."
        actions={
          <div className="flex flex-wrap gap-2">
            <Button
              size="sm"
              variant="outline"
              icon={loadingCanonical ? <InlineSpinner size={14} /> : <RefreshCw size={14} />}
              onClick={loadCanonical}
              disabled={saving || loadingCanonical || loading}
            >
              {loadingCanonical ? 'Đang nạp…' : 'Nạp bản chuẩn (Điều 12 mới)'}
            </Button>
            <Button
              size="sm"
              icon={saving ? <InlineSpinner size={14} className="border-t-white" /> : <Save size={14} />}
              onClick={publish}
              disabled={saving || loadingCanonical}
            >
              {saving ? 'Đang lưu…' : 'Phát hành phiên bản mới'}
            </Button>
          </div>
        }
      />
      <div className="grid gap-5 xl:grid-cols-[minmax(0,1fr)_19rem]">
        <Card>
          <label className="block text-sm font-semibold text-slate-800">
            Tên mẫu
            <input
              className="mt-2 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm outline-none focus:border-blue-500 focus:ring-2 focus:ring-blue-100"
              value={name}
              onChange={(event) => setName(event.target.value)}
            />
          </label>
          <div className="mt-4 rounded-lg border border-blue-100 bg-blue-50 px-3 py-2 text-xs leading-relaxed text-blue-900">
            Dùng biến như <code>{'{{ten_truong}}'}</code>, <code>{'{{so_hoc_sinh}}'}</code>,{' '}
            <code>{'{{don_gia}}'}</code> (HS), <code>{'{{don_gia_gv}}'}</code> (GV),{' '}
            <code>{'{{don_gia_ph}}'}</code> (PH), <code>{'{{thanh_tien_hs}}'}</code>,{' '}
            <code>{'{{thanh_tien_gv}}'}</code>, <code>{'{{thanh_tien_ph}}'}</code>,{' '}
            <code>{'{{tong_gia_tri}}'}</code>, <code>{'{{tom_tat_chinh_sach_huy}}'}</code>. Hệ thống sẽ
            điền số liệu từ đề xuất khi Sales tạo bản nháp.
          </div>
          <div className="mt-3 rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-xs leading-relaxed text-amber-950">
            <strong>Điều 12 (hủy chuyến)</strong> khớp policy <code>TOUR_CANCELLATION</code>: ≥14 ngày
            hoàn gần như toàn bộ (trừ phí cố định); 7–13 ngày giữ 50% cọc; 3–6 ngày giữ 100% cọc; dưới
            3 ngày không hoàn; lỗi Bên B / bất khả kháng hoàn số đã thu trừ chi phí bắt buộc. Bấm{' '}
            <em>Nạp bản chuẩn</em> rồi <em>Phát hành</em> — không đè HĐ đã ký.
          </div>
          <div className="mt-4">
            {loading ? (
              <div className="flex h-80 items-center justify-center">
                <InlineSpinner />
              </div>
            ) : (
              <ContractRichTextEditor value={content} onChange={setContent} />
            )}
          </div>
        </Card>
        <Card className="h-fit">
          <p className="flex items-center gap-2 text-sm font-semibold text-slate-900">
            <History size={16} /> Phiên bản
          </p>
          <div className="mt-3 space-y-2">
            {templates.map((template) => (
              <button
                key={template.id}
                type="button"
                onClick={() => {
                  setName(template.name)
                  setContent(template.content || '')
                }}
                className="w-full rounded-lg border border-slate-200 p-3 text-left transition hover:border-blue-300 hover:bg-blue-50"
              >
                <p className="text-sm font-medium text-slate-800">
                  v{template.version} · {template.status === 'ACTIVE' ? 'Đang áp dụng' : 'Đã thay thế'}
                </p>
                <p className="mt-1 text-xs text-slate-500">{template.name}</p>
              </button>
            ))}
            {!loading && templates.length === 0 ? (
              <p className="text-xs text-slate-500">Chưa có mẫu nào.</p>
            ) : null}
          </div>
          <div className="mt-4 rounded-lg bg-slate-50 p-3 text-xs leading-relaxed text-slate-600">
            <FileText size={15} className="mb-1 text-slate-500" />
            Hợp đồng đã tạo giữ snapshot riêng, nên phát hành mẫu mới không làm thay đổi bản nháp cũ.
          </div>
        </Card>
      </div>
    </>
  )
}
