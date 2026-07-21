import React from 'react'
import { IncidentStatusBadge } from './IncidentStatusBadge'
import { IncidentSeverityChip } from './IncidentSeverityChip'
import {
  INCIDENT_TYPE_LABELS,
  INCIDENT_SEVERITY_COLORS,
  IncidentStatus,
} from '../types/incident.types'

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
}) {
  if (!incident && !isLoading) return null

  const canAcknowledge = incident?.status === IncidentStatus.OPEN
  const canEscalate = incident?.status !== IncidentStatus.RESOLVED &&
    incident?.status !== IncidentStatus.CLOSED
  const canResolve = incident?.status !== IncidentStatus.RESOLVED &&
    incident?.status !== IncidentStatus.CLOSED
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
          <div style={styles.actionRow}>
            {canAcknowledge && (
              <button style={styles.ackBtn} onClick={onAcknowledge}>
                ✓ Tiếp nhận
              </button>
            )}
            {canEscalate && (
              <button style={styles.escalateBtn} onClick={onEscalate}>
                ⬆ Leo thang
              </button>
            )}
            {canResolve && (
              <button style={styles.resolveBtn} onClick={onResolve}>
                ✅ Giải quyết
              </button>
            )}
          </div>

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
              <MetaItem icon="👤" label="Người báo cáo"
                value={`${incident.reporterId} (${incident.reporterRole})`} />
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

          {/* Affected students */}
          {incident.affectedStudentIds?.length > 0 && (
            <div style={styles.section}>
              <p style={styles.sectionTitle}>
                Học sinh liên quan ({incident.affectedStudentIds.length})
              </p>
              <div style={styles.studentList}>
                {incident.affectedStudentIds.map((sid) => (
                  <span key={sid} style={styles.studentChip}>
                    👤 {sid}
                  </span>
                ))}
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

          {/* Evidence */}
          {incident.evidences?.length > 0 && (
            <div style={styles.section}>
              <p style={styles.sectionTitle}>
                Bằng chứng ({incident.evidences.length})
              </p>
              <div style={styles.evidenceList}>
                {incident.evidences.map((ev) => (
                  <EvidenceItem key={ev.id} evidence={ev} />
                ))}
              </div>
            </div>
          )}
        </div>
      ) : null}
    </div>
  )
}

function MetaItem({ icon, label, value }) {
  return (
    <div style={{ marginBottom: '10px' }}>
      <span style={{ fontSize: '11px', color: '#6B7280', display: 'block' }}>
        {icon} {label}
      </span>
      <span style={{ fontSize: '13px', color: '#D1D5DB', fontWeight: 500 }}>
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
    backgroundColor: '#1A1D27',
    borderLeft: '1px solid #2D3047',
    display: 'flex',
    flexDirection: 'column',
    height: '100%',
    overflowY: 'auto',
  },
  panelHeader: {
    padding: '20px',
    borderBottom: '1px solid #2D3047',
    display: 'flex',
    gap: '12px',
    alignItems: 'flex-start',
    backgroundColor: '#13151F',
  },
  headerBadges: {
    display: 'flex', gap: '8px', flexWrap: 'wrap', marginBottom: '8px',
  },
  panelTitle: {
    color: '#F9FAFB', fontSize: '16px', fontWeight: 700,
    margin: '0 0 4px 0',
  },
  incidentType: { color: '#9CA3AF', fontSize: '12px', margin: 0 },
  closeBtn: {
    background: 'none', border: 'none',
    color: '#6B7280', fontSize: '18px', cursor: 'pointer',
    padding: '0', flexShrink: 0,
  },
  offlineBadge: {
    fontSize: '11px', color: '#FCD34D',
    backgroundColor: '#78350F44', border: '1px solid #FCD34D44',
    padding: '2px 8px', borderRadius: '20px',
  },
  loading: {
    display: 'flex', alignItems: 'center', justifyContent: 'center',
    flex: 1, color: '#6B7280', fontSize: '14px',
  },
  body: { padding: '20px', flex: 1 },
  actionRow: {
    display: 'flex', gap: '8px', flexWrap: 'wrap', marginBottom: '20px',
  },
  ackBtn: {
    padding: '8px 14px', borderRadius: '8px',
    border: '1px solid #34D39944', backgroundColor: '#34D39922',
    color: '#34D399', fontWeight: 700, cursor: 'pointer', fontSize: '13px',
  },
  escalateBtn: {
    padding: '8px 14px', borderRadius: '8px',
    border: '1px solid #F4433644', backgroundColor: '#F4433622',
    color: '#F44336', fontWeight: 700, cursor: 'pointer', fontSize: '13px',
  },
  resolveBtn: {
    padding: '8px 14px', borderRadius: '8px',
    border: '1px solid #10B98144', backgroundColor: '#10B98122',
    color: '#10B981', fontWeight: 700, cursor: 'pointer', fontSize: '13px',
  },
  section: { marginBottom: '20px' },
  sectionTitle: {
    color: '#9CA3AF', fontSize: '11px', fontWeight: 700,
    textTransform: 'uppercase', letterSpacing: '0.05em',
    marginBottom: '10px',
  },
  metaGrid: { display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '4px' },
  description: {
    color: '#D1D5DB', fontSize: '13px', lineHeight: '1.6',
    backgroundColor: '#13151F', borderRadius: '8px', padding: '12px',
  },
  studentList: { display: 'flex', flexWrap: 'wrap', gap: '6px' },
  studentChip: {
    fontSize: '12px', color: '#A78BFA',
    backgroundColor: '#7C3AED22', border: '1px solid #7C3AED44',
    padding: '4px 10px', borderRadius: '20px',
  },
  resolutionBox: {
    backgroundColor: '#064E3B', border: '1px solid #10B98144',
    borderRadius: '8px', padding: '12px',
    color: '#A7F3D0', fontSize: '13px', lineHeight: '1.6',
  },
  evidenceList: { display: 'flex', flexDirection: 'column', gap: '10px' },
  evidenceItem: {
    backgroundColor: '#13151F', borderRadius: '8px',
    padding: '12px', border: '1px solid #2D3047',
  },
  evidenceImg: {
    width: '100%', borderRadius: '6px',
    maxHeight: '200px', objectFit: 'cover', marginBottom: '6px',
  },
  noteText: { color: '#D1D5DB', fontSize: '13px', margin: '0 0 6px 0' },
  fileLink: { color: '#60A5FA', fontSize: '13px', display: 'block', marginBottom: '6px' },
  evidenceMeta: { color: '#6B7280', fontSize: '11px' },
}
