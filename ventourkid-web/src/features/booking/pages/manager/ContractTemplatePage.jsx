import { useEffect, useState } from 'react'
import { FileText, History, Save } from 'lucide-react'
import { toast } from 'sonner'

import Button from '../../../../shared/components/ui/Button'
import Card from '../../../../shared/components/ui/Card'
import InlineSpinner from '../../../../shared/components/ui/InlineSpinner'
import PageHeader from '../../../../shared/components/ui/PageHeader'
import ContractRichTextEditor from '../../components/ContractRichTextEditor'
import { listContractTemplates, getActiveContractTemplate, publishContractTemplate } from '../../api/bookingApi'

const DEFAULT_TEMPLATE = `<h1>HỢP ĐỒNG DỊCH VỤ TỔ CHỨC CHUYẾN THAM QUAN</h1><p style="text-align:center"><em>Số: ……/HĐDV-VTK</em></p><p>Hôm nay, ngày …… tháng …… năm ……, hai bên gồm:</p><table><tbody><tr><td><strong>BÊN A — NHÀ TRƯỜNG</strong><br>Đơn vị: {{ten_truong}}<br>Đại diện: {{nguoi_lien_he}}</td><td><strong>BÊN B — VENTOURKIDS</strong><br>Đại diện: {{dai_dien_b}}<br>Điện thoại: {{dien_thoai_b}}</td></tr></tbody></table><h2>ĐIỀU 1. NỘI DUNG CHUYẾN ĐI</h2><p>Khối lớp: {{khoi_lop}}; số học sinh: {{so_hoc_sinh}}; giáo viên đi cùng: {{so_giao_vien}}; phụ huynh đi cùng: {{so_phu_huynh}}; ngày tham quan: {{ngay_tham_quan}}.</p><p>Hoạt động: {{danh_sach_hoat_dong}}</p><h2>ĐIỀU 2. GIÁ TRỊ VÀ THANH TOÁN</h2><p>Đơn giá học sinh: {{don_gia}}.</p><p>Đơn giá giáo viên: {{don_gia_gv}} (0 = miễn phí).</p><p>Đơn giá phụ huynh: {{don_gia_ph}} (0 = miễn phí).</p><p>Thành tiền học sinh: {{so_hoc_sinh}} × {{don_gia}} = {{thanh_tien_hs}}.</p><p>Thành tiền giáo viên: {{so_giao_vien}} × {{don_gia_gv}} = {{thanh_tien_gv}}.</p><p>Thành tiền phụ huynh: {{so_phu_huynh}} × {{don_gia_ph}} = {{thanh_tien_ph}}.</p><p>Tổng giá trị dự kiến: {{tong_gia_tri}}. Đặt cọc: {{tien_coc}}.</p><h2>ĐIỀU 3. HIỆU LỰC</h2><p>Hợp đồng được lập thành 02 bản có giá trị pháp lý như nhau, mỗi bên giữ 01 bản.</p><table><tbody><tr><td style="text-align:center"><strong>ĐẠI DIỆN BÊN A</strong><br><em>(Ký, ghi rõ họ tên)</em></td><td style="text-align:center"><strong>ĐẠI DIỆN BÊN B</strong><br><em>(Ký, ghi rõ họ tên)</em></td></tr></tbody></table>`

export default function ContractTemplatePage() {
  const [name, setName] = useState('Hợp đồng dịch vụ tổ chức chuyến tham quan')
  const [content, setContent] = useState(DEFAULT_TEMPLATE)
  const [templates, setTemplates] = useState([])
  const [loading, setLoading] = useState(true)
  const [saving, setSaving] = useState(false)
  const reload = async () => {
    setLoading(true)
    try {
      const [active, history] = await Promise.all([getActiveContractTemplate(), listContractTemplates()])
      setTemplates(history)
      if (active) { setName(active.name); setContent(active.content || DEFAULT_TEMPLATE) }
    } catch (error) { toast.error(error?.message || 'Không tải được mẫu hợp đồng.') } finally { setLoading(false) }
  }
  useEffect(() => { reload() }, [])
  const publish = async () => {
    if (!name.trim() || !content.trim()) { toast.warning('Nhập tên và nội dung mẫu hợp đồng trước khi lưu.'); return }
    setSaving(true)
    try { const saved = await publishContractTemplate({ name: name.trim(), content }); toast.success(`Đã phát hành mẫu hợp đồng phiên bản ${saved.version}.`); await reload() } catch (error) { toast.error(error?.message || 'Không thể lưu mẫu hợp đồng.') } finally { setSaving(false) }
  }
  return <><PageHeader crumbs={[{ label: 'Quản lý tour' }, { label: 'Mẫu hợp đồng' }]} title="Mẫu hợp đồng" description="Soạn điều khoản chuẩn; khi phát hành, mẫu hiện tại được lưu thành phiên bản mới và dùng cho các hợp đồng tạo sau đó." actions={<Button size="sm" icon={saving ? <InlineSpinner size={14} className="border-t-white" /> : <Save size={14} />} onClick={publish} disabled={saving}>{saving ? 'Đang lưu…' : 'Phát hành phiên bản mới'}</Button>} /><div className="grid gap-5 xl:grid-cols-[minmax(0,1fr)_19rem]"><Card><label className="block text-sm font-semibold text-slate-800">Tên mẫu<input className="mt-2 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm outline-none focus:border-blue-500 focus:ring-2 focus:ring-blue-100" value={name} onChange={(event) => setName(event.target.value)} /></label><div className="mt-4 rounded-lg border border-blue-100 bg-blue-50 px-3 py-2 text-xs leading-relaxed text-blue-900">Dùng biến như <code>{'{{ten_truong}}'}</code>, <code>{'{{so_hoc_sinh}}'}</code>, <code>{'{{don_gia}}'}</code> (HS), <code>{'{{don_gia_gv}}'}</code> (GV), <code>{'{{don_gia_ph}}'}</code> (PH), <code>{'{{thanh_tien_hs}}'}</code>, <code>{'{{thanh_tien_gv}}'}</code>, <code>{'{{thanh_tien_ph}}'}</code>, <code>{'{{tong_gia_tri}}'}</code>. Hệ thống sẽ điền số liệu từ đề xuất khi Sales tạo bản nháp.</div><div className="mt-4">{loading ? <div className="flex h-80 items-center justify-center"><InlineSpinner /></div> : <ContractRichTextEditor value={content} onChange={setContent} />}</div></Card><Card className="h-fit"><p className="flex items-center gap-2 text-sm font-semibold text-slate-900"><History size={16} /> Phiên bản</p><div className="mt-3 space-y-2">{templates.map((template) => <button key={template.id} type="button" onClick={() => { setName(template.name); setContent(template.content || DEFAULT_TEMPLATE) }} className="w-full rounded-lg border border-slate-200 p-3 text-left transition hover:border-blue-300 hover:bg-blue-50"><p className="text-sm font-medium text-slate-800">v{template.version} · {template.status === 'ACTIVE' ? 'Đang áp dụng' : 'Đã thay thế'}</p><p className="mt-1 text-xs text-slate-500">{template.name}</p></button>)}{!loading && templates.length === 0 ? <p className="text-xs text-slate-500">Chưa có mẫu nào.</p> : null}</div><div className="mt-4 rounded-lg bg-slate-50 p-3 text-xs leading-relaxed text-slate-600"><FileText size={15} className="mb-1 text-slate-500" />Hợp đồng đã tạo giữ snapshot riêng, nên phát hành mẫu mới không làm thay đổi bản nháp cũ.</div></Card></div></>
}
