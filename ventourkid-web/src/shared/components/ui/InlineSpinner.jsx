/** Spinner nhỏ cho nút/select đang chờ API. */
export default function InlineSpinner({ size = 14, className = '' }) {
  return (
    <span
      className={`inline-block shrink-0 animate-spin rounded-full border-2 border-neutral-200 border-t-neutral-600 ${className}`}
      style={{ width: size, height: size }}
      role="status"
      aria-label="Đang xử lý"
    />
  )
}
