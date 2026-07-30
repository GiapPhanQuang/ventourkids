import { useForm, useWatch } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { escalateIncidentSchema } from '../schemas/incidentSchemas'
import {
  IncidentSeverity,
  INCIDENT_SEVERITY_LABELS,
  INCIDENT_SEVERITY_COLORS,
} from '../types/incident.types'
import { incidentTheme as t } from '../incidentTheme'

/**
 * EscalateIncidentModal — Form dialog for Tour Manager to escalate severity.
 * UC-INC-04, BR-101, BR-102
 *
 * @param {{
 *   incidentId: string,
 *   currentSeverity: string,
 *   onClose: () => void,
 *   onSubmit: (incidentId, payload) => Promise<void>,
 *   isLoading: boolean
 * }} props
 */
export function EscalateIncidentModal({
  incidentId,
  currentSeverity,
  onClose,
  onSubmit,
  isLoading = false,
}) {
  const { register, handleSubmit, control, formState: { errors } } = useForm({
    resolver: zodResolver(escalateIncidentSchema),
    defaultValues: {
      newSeverity: IncidentSeverity.HIGH,
      reason: '',
    },
  })

  const watchedSeverity = useWatch({ control, name: 'newSeverity' })

  const availableSeverities = Object.values(IncidentSeverity).filter(
    (s) => s !== currentSeverity
  )

  const doSubmit = async (values) => {
    await onSubmit(incidentId, values)
    onClose()
  }

  return (
    <div style={styles.overlay} onClick={onClose}>
      <div style={styles.modal} onClick={(e) => e.stopPropagation()}>
        {/* Header */}
        <div style={styles.header}>
          <h3 style={styles.title}>⬆ Leo thang sự cố</h3>
          <button style={styles.closeBtn} onClick={onClose}>✕</button>
        </div>

        {/* Current severity */}
        <div style={styles.currentRow}>
          <span style={styles.label}>Mức độ hiện tại:</span>
          <span style={{
            fontWeight: 700,
            color: INCIDENT_SEVERITY_COLORS[currentSeverity],
          }}>
            {INCIDENT_SEVERITY_LABELS[currentSeverity]}
          </span>
        </div>

        <form onSubmit={handleSubmit(doSubmit)}>
          {/* New severity selector */}
          <div style={styles.field}>
            <label style={styles.label}>Mức độ mới *</label>
            <div style={styles.severityGrid}>
              {availableSeverities.map((sev) => {
                const color = INCIDENT_SEVERITY_COLORS[sev]
                const isSelected = watchedSeverity === sev
                return (
                  <label key={sev} style={{
                    ...styles.severityOption,
                    borderColor: isSelected ? color : t.border.default,
                    backgroundColor: isSelected ? `${color}14` : t.surface.subtle,
                    cursor: 'pointer',
                  }}>
                    <input
                      type="radio"
                      value={sev}
                      {...register('newSeverity')}
                      style={{ display: 'none' }}
                    />
                    <span style={{ color, fontWeight: 700, fontSize: '13px' }}>
                      {INCIDENT_SEVERITY_LABELS[sev]}
                    </span>
                  </label>
                )
              })}
            </div>
            {errors.newSeverity && (
              <p style={styles.error}>{errors.newSeverity.message}</p>
            )}
          </div>

          {/* Reason */}
          <div style={styles.field}>
            <label style={styles.label}>Lý do leo thang *</label>
            <textarea
              {...register('reason')}
              rows={4}
              placeholder="Mô tả lý do tại sao cần leo thang mức độ này..."
              style={styles.textarea}
            />
            {errors.reason && (
              <p style={styles.error}>{errors.reason.message}</p>
            )}
          </div>

          {/* Actions */}
          <div style={styles.actions}>
            <button type="button" style={styles.cancelBtn} onClick={onClose}>
              Hủy
            </button>
            <button
              type="submit"
              style={styles.submitBtn}
              disabled={isLoading}
            >
              {isLoading ? 'Đang xử lý...' : 'Xác nhận leo thang'}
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
    borderRadius: '16px',
    padding: '28px',
    width: '100%',
    maxWidth: '480px',
    boxShadow: '0 24px 60px rgba(0,0,0,0.12)',
  },
  header: {
    display: 'flex',
    justifyContent: 'space-between',
    alignItems: 'center',
    marginBottom: '20px',
  },
  title: { color: t.text.primary, fontSize: '18px', fontWeight: 700, margin: 0 },
  closeBtn: {
    background: 'none', border: 'none',
    color: t.text.muted, fontSize: '18px', cursor: 'pointer',
  },
  currentRow: {
    display: 'flex', gap: '8px', alignItems: 'center',
    marginBottom: '20px',
    padding: '10px 14px',
    backgroundColor: t.surface.subtle,
    borderRadius: '8px',
    fontSize: '13px',
    border: `1px solid ${t.border.light}`,
  },
  field: { marginBottom: '16px' },
  label: { color: t.text.secondary, fontSize: '12px', fontWeight: 600, marginBottom: '8px', display: 'block' },
  severityGrid: { display: 'grid', gridTemplateColumns: 'repeat(3, 1fr)', gap: '8px' },
  severityOption: {
    padding: '10px', borderRadius: '8px',
    border: '1.5px solid', textAlign: 'center',
    transition: 'all 0.15s',
  },
  textarea: {
    width: '100%', padding: '12px 14px',
    backgroundColor: '#FFFFFF',
    border: `1px solid ${t.border.default}`,
    borderRadius: '8px',
    color: t.text.primary, fontSize: '13px',
    resize: 'vertical', outline: 'none',
    fontFamily: 'inherit',
    boxSizing: 'border-box',
  },
  error: { color: '#DC2626', fontSize: '12px', marginTop: '4px' },
  actions: { display: 'flex', gap: '10px', justifyContent: 'flex-end', marginTop: '24px' },
  cancelBtn: {
    padding: '10px 20px', borderRadius: '8px',
    border: `1px solid ${t.border.default}`, backgroundColor: '#FFFFFF',
    color: t.text.secondary, fontWeight: 600, cursor: 'pointer', fontSize: '14px',
  },
  submitBtn: {
    padding: '10px 20px', borderRadius: '8px',
    border: 'none', backgroundColor: '#DC2626',
    color: '#fff', fontWeight: 700, cursor: 'pointer', fontSize: '14px',
  },
}
