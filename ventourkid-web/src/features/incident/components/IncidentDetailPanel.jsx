import { IncidentStatusBadge } from './IncidentStatusBadge'
import { IncidentSeverityChip } from './IncidentSeverityChip'
import {
  INCIDENT_TYPE_LABELS,
  INCIDENT_SEVERITY_COLORS,
  IncidentStatus,
  REPORTER_ROLE_LABELS,
} from '../types/incident.types'
import { incidentTheme as t } from '../incidentTheme'
import Map4dMapPanel from '../../tracking/components/Map4dMapPanel'

/**
 * IncidentDetailPanel — Right-side slide-in panel for full incident detail.
 *
 * Shows: header info, description, affected students, evidence list,
 * and action buttons (acknowledge · escalate · resolve).
 *
 * @param {{
 *   incident: Object | null,
 *   isLoading: boolean,
 *   onClose: () => void,
 *   onAcknowledge: () => void,
 *   onEscalate: () => void,
 *   onResolve: () => void,
 * }} props
 */
export function IncidentDetailPanel({
  incident,
  isLoading,
  onClose,
  onAcknowledge,
  onEscalate,
  onResolve,
  readOnly = false,
}) {
  if (!incident && !isLoading) return null

  const canAcknowledge = !readOnly && incident?.status === IncidentStatus.OPEN
  const canEscalate = !readOnly && incident?.status !== IncidentStatus.RESOLVED &&
    incident?.status !== IncidentStatus.CLOSED
  const canResolve = !readOnly && (incident?.status === IncidentStatus.ACKNOWLEDGED ||
    incident?.status === IncidentStatus.ESCALATED)
  const severityColor = incident
    ? INCIDENT_SEVERITY_COLORS[incident.severity] ?? '#9E9E9E'
    : '#9E9E9E'

  return (
    <div style={styles.panel}>
      {/* Header */}
      <div style={{ ...styles.panelHeader, borderLeft: `4px solid ${severityColor}` }}>
        <div style={{ flex: 1 }}>
          <div style={styles.headerBadges}>
            {incident && <IncidentStatusBadge status={incident.status} />}
            {incident && <IncidentSeverityChip severity={incident.severity} />}
            {incident?.offlineCreated && (
              <span style={styles.offlineBadge}>📴 Offline</span>
            )}
          </div>
          <h2 style={styles.panelTitle}>
            {isLoading ? 'Đang tải...' : incident?.title}
          </h2>
          <p style={styles.incidentType}>
            {incident ? INCIDENT_TYPE_LABELS[incident.incidentType] : ''}
          </p>
        </div>
        <button style={styles.closeBtn} onClick={onClose}>✕</button>
      </div>

      {isLoading ? (
        <div style={styles.loading}>Đang tải chi tiết...</div>
      ) : incident ? (
        <div style={styles.body}>
          {/* Action buttons */}
          {!readOnly ? (
          <div style={styles.actionRow}>
            {canAcknowledge && (
              <button style={styles.ackBtn} onClick={onAcknowledge} title="Xác nhận đã nhận được báo cáo và bắt đầu xử lý">
                ✓ Tiếp nhận
              </button>
            )}
            {canEscalate && (
              <button style={styles.escalateBtn} onClick={onEscalate} title="Tăng mức độ nghiêm trọng khi sự cố phức tạp hơn">
                ⬆ Leo thang
              </button>
            )}
            {canResolve && (
              <button style={styles.resolveBtn} onClick={onResolve} title="Ghi nhận sự cố đã được xử lý xong">
                ✅ Giải quyết
              </button>
            )}
          </div>
          ) : (
            <p style={styles.workflowHint}>
              Chế độ xem của nhà trường — chỉ theo dõi trạng thái sự cố (không tiếp nhận / leo thang / giải quyết).
            </p>
          )}
          {!readOnly && incident.status === IncidentStatus.OPEN && (
            <p style={styles.workflowHint}>
              Bước 1: nhấn <strong>Tiếp nhận</strong> để xác nhận đã nhận báo cáo. Sau đó mới có thể <strong>Giải quyết</strong>.
            </p>
          )}

          {/* Meta info */}
          <div style={styles.section}>
            <div style={styles.metaGrid}>
              <MetaItem icon="🕐" label="Thời gian xảy ra"
                value={incident.incidentTime
                  ? new Date(incident.incidentTime).toLocaleString('vi-VN')
                  : '—'} />
              <MetaItem icon="📍" label="Vị trí"
                value={incident.locationText ?? 'Không rõ'} />
              {incident.latitude && incident.longitude && (
                <MetaItem icon="🗺" label="Tọa độ GPS"
                  value={`${incident.latitude.toFixed(5)}, ${incident.longitude.toFixed(5)}`} />
              )}
              <MetaItem icon="🚌" label="Chuyến tour"
                value={incident.tourName ?? 'Chuyến đi'} />
              {incident.schoolName && (
                <MetaItem icon="🏫" label="Trường"
                  value={incident.schoolName} />
              )}
              <MetaItem icon="👤" label="Người báo cáo"
                value={`${incident.reporterName ?? 'Không rõ'} (${REPORTER_ROLE_LABELS[incident.reporterRole] ?? incident.reporterRole ?? '—'})`} />
              {incident.acknowledgedAt && (
                <MetaItem icon="✅" label="Đã tiếp nhận lúc"
                  value={new Date(incident.acknowledgedAt).toLocaleString('vi-VN')} />
              )}
              {incident.resolvedAt && (
                <MetaItem icon="🏁" label="Giải quyết lúc"
                  value={new Date(incident.resolvedAt).toLocaleString('vi-VN')} />
              )}
            </div>
          </div>

          {/* Description */}
          {incident.description && (
            <div style={styles.section}>
              <p style={styles.sectionTitle}>Mô tả sự cố</p>
              <p style={styles.description}>{incident.description}</p>
            </div>
          )}

          {incident.incidentType === 'LOST_STUDENT' && incident.operationalContextSnapshot && (
            <OperationalContext context={incident.operationalContextSnapshot} />
          )}

          {/* Affected students */}
          {(incident.affectedStudents?.length > 0 || incident.affectedStudentIds?.length > 0) && (
            <div style={styles.section}>
              <p style={styles.sectionTitle}>
                Học sinh liên quan ({incident.affectedStudents?.length || incident.affectedStudentIds?.length || 0})
              </p>
              <div style={styles.studentList}>
                {(incident.affectedStudents?.length
                  ? incident.affectedStudents.map((student) => (
                      <span
                        key={student.id}
                        style={styles.studentChip}
                        title={student.id}
                      >
                        👤 {student.displayName || 'Không rõ tên'}
                      </span>
                    ))
                  : incident.affectedStudentIds.map((sid) => (
                      <span key={sid} style={styles.studentChip} title={String(sid)}>
                        👤 {incident.affectedStudentNames?.[sid]
                          || incident.affectedStudentNames?.[String(sid)]
                          || 'Không rõ tên'}
                      </span>
                    )))}
              </div>
            </div>
          )}

          {/* Resolution note */}
          {incident.resolutionNote && (
            <div style={styles.section}>
              <p style={styles.sectionTitle}>Ghi chú giải quyết</p>
              <div style={styles.resolutionBox}>
                {incident.resolutionNote}
              </div>
            </div>
          )}

          {/* Evidence from field report (stored on incident_reports.evidences) */}
          <div style={styles.section}>
            <p style={styles.sectionTitle}>
              Bằng chứng từ hiện trường ({incident.evidences?.length ?? 0})
            </p>
            {incident.evidences?.length > 0 ? (
              <div style={styles.evidenceList}>
                {incident.evidences.map((ev) => (
                  <EvidenceItem key={ev.id} evidence={ev} />
                ))}
              </div>
            ) : (
              <p style={styles.evidenceEmpty}>
                HDV/GV chưa đính kèm ảnh hoặc ghi chú khi báo cáo.
              </p>
            )}
          </div>
        </div>
      ) : null}
    </div>
  )
}

function OperationalContext({ context }) {
  const attendance = context.lastAttendance || {}
  const vehicle = context.vehicleAssignment || {}
  const vehicleLocation = context.vehicleLocation || {}
  const trail = context.personalTrackerTrail || {}
  const points = Array.isArray(trail.points) ? trail.points : []
  return (
    <div style={styles.section}>
      <p style={styles.sectionTitle}>Dấu vết vận hành khi báo cáo</p>
      <p style={styles.contextLine}>Xe/nhóm: {vehicle.label || 'Chưa phân xe'}</p>
      <p style={styles.contextLine}>Điểm danh cuối: {attendance.checkpointName || 'Không có dữ liệu'}</p>
      <p style={styles.contextLine}>GPS điện thoại HDV: {vehicleLocation.status === 'FOUND' || points.length > 0 ? 'Có dữ liệu — vị trí HDV/xe, không phải vị trí học sinh' : 'Không có dữ liệu'}</p>
      {points.length > 0 ? (
        <div style={styles.trailBox}>
          <strong>Lộ trình GPS điện thoại HDV — 60 phút trước báo cáo</strong>
          <p style={styles.contextLine}>Có {points.length} điểm GPS. Điểm cuối: {new Date(points[points.length - 1].recordedAt).toLocaleString('vi-VN')}.</p>
          <Map4dMapPanel trail={points} style={{ height: 260, marginTop: 10 }} />
          <p style={styles.contextHint}>Lộ trình là GPS điện thoại HDV, không khẳng định tuyệt đối vị trí học sinh.</p>
        </div>
      ) : <p style={styles.contextLine}>Không có lịch sử GPS điện thoại HDV.</p>}
    </div>
  )
}

function MetaItem({ icon, label, value }) {
  return (
    <div style={{ marginBottom: '10px' }}>
      <span style={{ fontSize: '11px', color: t.text.secondary, display: 'block' }}>
        {icon} {label}
      </span>
      <span style={{ fontSize: '13px', color: t.text.primary, fontWeight: 500 }}>
        {value}
      </span>
    </div>
  )
}

function EvidenceItem({ evidence }) {
  const isImage = evidence.evidenceType === 'IMAGE'
  const isNote = evidence.evidenceType === 'NOTE'

  return (
    <div style={styles.evidenceItem}>
      {isImage && evidence.fileUrl ? (
        <img
          src={evidence.fileUrl}
          alt={evidence.description ?? 'Ảnh bằng chứng'}
          style={styles.evidenceImg}
          onError={(e) => { e.target.style.display = 'none' }}
        />
      ) : isNote ? (
        <p style={styles.noteText}>{evidence.noteContent}</p>
      ) : (
        <a
          href={evidence.fileUrl}
          target="_blank"
          rel="noreferrer"
          style={styles.fileLink}
        >
          📎 {evidence.description ?? evidence.evidenceType}
        </a>
      )}
      <span style={styles.evidenceMeta}>
        {evidence.evidenceType} •{' '}
        {new Date(evidence.uploadedAt).toLocaleString('vi-VN')}
      </span>
    </div>
  )
}

const styles = {
  panel: {
    width: '420px',
    minWidth: '380px',
    backgroundColor: t.surface.card,
    borderLeft: `1px solid ${t.border.default}`,
    display: 'flex',
    flexDirection: 'column',
    height: '100%',
    overflowY: 'auto',
  },
  panelHeader: {
    padding: '20px',
    borderBottom: `1px solid ${t.border.default}`,
    display: 'flex',
    gap: '12px',
    alignItems: 'flex-start',
    backgroundColor: t.surface.subtle,
  },
  headerBadges: {
    display: 'flex', gap: '8px', flexWrap: 'wrap', marginBottom: '8px',
  },
  panelTitle: {
    color: t.text.primary, fontSize: '16px', fontWeight: 700,
    margin: '0 0 4px 0',
  },
  incidentType: { color: t.text.secondary, fontSize: '12px', margin: 0 },
  closeBtn: {
    background: 'none', border: 'none',
    color: t.text.muted, fontSize: '18px', cursor: 'pointer',
    padding: '0', flexShrink: 0,
  },
  offlineBadge: {
    fontSize: '11px', color: '#B45309',
    backgroundColor: '#FFFBEB', border: '1px solid #FDE68A',
    padding: '2px 8px', borderRadius: '20px',
  },
  loading: {
    display: 'flex', alignItems: 'center', justifyContent: 'center',
    flex: 1, color: t.text.secondary, fontSize: '14px',
  },
  body: { padding: '20px', flex: 1 },
  actionRow: {
    display: 'flex', gap: '8px', flexWrap: 'wrap', marginBottom: '12px',
  },
  workflowHint: {
    color: t.text.secondary,
    fontSize: '12px',
    lineHeight: 1.5,
    margin: '0 0 16px 0',
    padding: '10px 12px',
    backgroundColor: '#FFFBEB',
    border: '1px solid #FDE68A',
    borderRadius: '8px',
  },
  ackBtn: {
    padding: '8px 14px', borderRadius: '8px',
    border: '1px solid #A7F3D0', backgroundColor: '#ECFDF5',
    color: '#059669', fontWeight: 700, cursor: 'pointer', fontSize: '13px',
  },
  escalateBtn: {
    padding: '8px 14px', borderRadius: '8px',
    border: '1px solid #FECACA', backgroundColor: '#FEF2F2',
    color: '#DC2626', fontWeight: 700, cursor: 'pointer', fontSize: '13px',
  },
  resolveBtn: {
    padding: '8px 14px', borderRadius: '8px',
    border: '1px solid #A7F3D0', backgroundColor: '#ECFDF5',
    color: '#059669', fontWeight: 700, cursor: 'pointer', fontSize: '13px',
  },
  section: { marginBottom: '20px' },
  contextLine: { color: t.text.primary, fontSize: '13px', margin: '0 0 6px' },
  contextHint: { color: t.text.muted, fontSize: '12px', margin: '6px 0 0' },
  trailBox: { backgroundColor: '#EFF6FF', border: '1px solid #BFDBFE', borderRadius: '8px', padding: '10px', marginTop: '10px', fontSize: '13px' },
  sectionTitle: {
    color: t.text.muted, fontSize: '11px', fontWeight: 700,
    textTransform: 'uppercase', letterSpacing: '0.05em',
    marginBottom: '10px',
  },
  metaGrid: { display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '4px' },
  description: {
    color: t.text.primary, fontSize: '13px', lineHeight: '1.6',
    backgroundColor: t.surface.subtle, borderRadius: '8px', padding: '12px',
    border: `1px solid ${t.border.light}`,
  },
  studentList: { display: 'flex', flexWrap: 'wrap', gap: '6px' },
  studentChip: {
    fontSize: '12px', color: '#6D28D9',
    backgroundColor: '#EDE9FE', border: '1px solid #DDD6FE',
    padding: '4px 10px', borderRadius: '20px',
  },
  resolutionBox: {
    backgroundColor: '#ECFDF5', border: '1px solid #A7F3D0',
    borderRadius: '8px', padding: '12px',
    color: '#065F46', fontSize: '13px', lineHeight: '1.6',
  },
  evidenceList: { display: 'flex', flexDirection: 'column', gap: '10px' },
  evidenceEmpty: {
    color: t.text.muted,
    fontSize: '13px',
    margin: 0,
    padding: '12px',
    backgroundColor: '#F9FAFB',
    border: `1px dashed ${t.border}`,
    borderRadius: '8px',
  },
  evidenceItem: {
    backgroundColor: t.surface.subtle, borderRadius: '8px',
    padding: '12px', border: `1px solid ${t.border.default}`,
  },
  evidenceImg: {
    width: '100%', borderRadius: '6px',
    maxHeight: '200px', objectFit: 'cover', marginBottom: '6px',
  },
  noteText: { color: t.text.primary, fontSize: '13px', margin: '0 0 6px 0' },
  fileLink: { color: '#2563EB', fontSize: '13px', display: 'block', marginBottom: '6px' },
  evidenceMeta: { color: t.text.muted, fontSize: '11px' },
}
