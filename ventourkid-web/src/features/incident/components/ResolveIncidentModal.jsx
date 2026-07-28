import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { resolveIncidentSchema } from '../schemas/incidentSchemas'
import { incidentTheme as t } from '../incidentTheme'

/**
 * ResolveIncidentModal — Form dialog for Tour Manager to resolve an incident.
 * UC-INC-05, BR-105
 *
 * @param {{
 *   incidentId: string,
 *   incidentTitle: string,
 *   onClose: () => void,
 *   onSubmit: (incidentId, payload) => Promise<void>,
 *   isLoading: boolean
 * }} props
 */
export function ResolveIncidentModal({
  incidentId,
  incidentTitle,
  onClose,
  onSubmit,
  isLoading = false,
}) {
  const { register, handleSubmit, formState: { errors } } = useForm({
    resolver: zodResolver(resolveIncidentSchema),
  })

  const doSubmit = async (values) => {
    await onSubmit(incidentId, values)
    onClose()
  }

  return (
    <div style={styles.overlay} onClick={onClose}>
      <div style={styles.modal} onClick={(e) => e.stopPropagation()}>
        {/* Header */}
        <div style={styles.header}>
          <h3 style={styles.title}>✅ Giải quyết sự cố</h3>
          <button style={styles.closeBtn} onClick={onClose}>✕</button>
        </div>

        {/* Incident name */}
        <p style={styles.subtitle}>{incidentTitle}</p>

        <form onSubmit={handleSubmit(doSubmit)}>
          <div style={styles.field}>
            <label style={styles.label}>
              Ghi chú giải quyết * (tối thiểu 20 ký tự)
            </label>
            <textarea
              {...register('resolutionNote')}
              rows={6}
              placeholder="Mô tả cách sự cố đã được xử lý, các bước đã thực hiện, và tình trạng hiện tại..."
              style={styles.textarea}
            />
            {errors.resolutionNote && (
              <p style={styles.error}>{errors.resolutionNote.message}</p>
            )}
          </div>

          <div style={styles.notice}>
            <span style={{ marginRight: 8 }}>ℹ️</span>
            Sau khi giải quyết, Tour Manager có thể xem lại sự cố trong lịch sử.
            Sự cố không bao giờ bị xóa (BR-58).
          </div>

          <div style={styles.actions}>
            <button type="button" style={styles.cancelBtn} onClick={onClose}>
              Hủy
            </button>
            <button type="submit" style={styles.submitBtn} disabled={isLoading}>
              {isLoading ? 'Đang xử lý...' : '✅ Xác nhận giải quyết'}
            </button>
          </div>
        </form>
      </div>
    </div>
  )
}

const styles = {
  overlay: {
    position: 'fixed', inset: 0,
    backgroundColor: 'rgba(17,24,39,0.45)',
    display: 'flex', alignItems: 'center', justifyContent: 'center',
    zIndex: 1000,
  },
  modal: {
    backgroundColor: t.surface.card,
    border: `1px solid ${t.border.default}`,
    borderRadius: '16px', padding: '28px',
    width: '100%', maxWidth: '500px',
    boxShadow: '0 24px 60px rgba(0,0,0,0.12)',
  },
  header: {
    display: 'flex', justifyContent: 'space-between', alignItems: 'center',
    marginBottom: '8px',
  },
  title: { color: t.text.primary, fontSize: '18px', fontWeight: 700, margin: 0 },
  subtitle: { color: t.text.secondary, fontSize: '13px', marginBottom: '20px' },
  closeBtn: {
    background: 'none', border: 'none',
    color: t.text.muted, fontSize: '18px', cursor: 'pointer',
  },
  field: { marginBottom: '16px' },
  label: {
    color: t.text.secondary, fontSize: '12px', fontWeight: 600,
    marginBottom: '8px', display: 'block',
  },
  textarea: {
    width: '100%', padding: '12px 14px',
    backgroundColor: '#FFFFFF', border: `1px solid ${t.border.default}`,
    borderRadius: '8px', color: t.text.primary, fontSize: '13px',
    resize: 'vertical', outline: 'none', fontFamily: 'inherit',
    boxSizing: 'border-box',
  },
  error: { color: '#DC2626', fontSize: '12px', marginTop: '4px' },
  notice: {
    backgroundColor: '#EFF6FF', border: '1px solid #BFDBFE',
    borderRadius: '8px', padding: '12px 14px',
    color: '#1D4ED8', fontSize: '12px', marginBottom: '20px',
  },
  actions: { display: 'flex', gap: '10px', justifyContent: 'flex-end' },
  cancelBtn: {
    padding: '10px 20px', borderRadius: '8px',
    border: `1px solid ${t.border.default}`, backgroundColor: '#FFFFFF',
    color: t.text.secondary, fontWeight: 600, cursor: 'pointer', fontSize: '14px',
  },
  submitBtn: {
    padding: '10px 24px', borderRadius: '8px',
    border: 'none', backgroundColor: '#059669',
    color: '#fff', fontWeight: 700, cursor: 'pointer', fontSize: '14px',
  },
}
