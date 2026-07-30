import { useEffect } from 'react'
import { X } from 'lucide-react'

/**
 * Slide-over panel from the right edge — đè lên nội dung hiện tại (không đẩy layout), giữ
 * nguyên tab/scroll đang làm bên dưới. Dùng cho thông tin tham khảo cần bật/tắt nhanh nhiều lần
 * khi đang thao tác ở màn hình chính, thay vì 1 tab riêng (mất ngữ cảnh) hay panel cố định song
 * song (chiếm diện tích thao tác) — xem hợp đồng của operator (2026-07-24) là ca dùng đầu tiên.
 */
function Drawer({ open, onClose, title, children, widthClassName = 'w-full max-w-md' }) {
  useEffect(() => {
    if (!open) return undefined
    const handleKey = (e) => {
      if (e.key === 'Escape') onClose()
    }
    window.addEventListener('keydown', handleKey)
    return () => window.removeEventListener('keydown', handleKey)
  }, [open, onClose])

  return (
    <div className={`fixed inset-0 z-40 ${open ? '' : 'pointer-events-none'}`} aria-hidden={!open}>
      <div
        className={`absolute inset-0 bg-black/30 transition-opacity duration-200 ${
          open ? 'opacity-100' : 'opacity-0'
        }`}
        onClick={onClose}
      />
      <div
        className={`absolute right-0 top-0 flex h-full ${widthClassName} flex-col bg-white shadow-2xl transition-transform duration-200 ${
          open ? 'translate-x-0' : 'translate-x-full'
        }`}
      >
        <div className="flex shrink-0 items-center justify-between border-b border-neutral-200 px-5 py-4">
          <p className="text-sm font-semibold text-neutral-900">{title}</p>
          <button onClick={onClose} className="text-neutral-400 hover:text-neutral-700" title="Đóng">
            <X size={18} />
          </button>
        </div>
        <div className="flex-1 overflow-y-auto p-5">{children}</div>
      </div>
    </div>
  )
}

export default Drawer
