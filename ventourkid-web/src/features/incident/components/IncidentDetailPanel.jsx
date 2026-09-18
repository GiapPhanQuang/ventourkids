import { useEffect, useState } from 'react'
import { IncidentStatusBadge } from './IncidentStatusBadge'
import { IncidentSeverityChip } from './IncidentSeverityChip'
import {
  INCIDENT_TYPE_LABELS,
  INCIDENT_SEVERITY_COLORS,
  IncidentStatus,
  REPORTER_ROLE_LABELS,
} from '../types/incident.types'
import { incidentTheme as t } from '../incidentTheme'

/**
 * Right-side incident panel: sticky header + actions, tabbed body so ops
 * do not scroll past SOP / contacts / evidence on every open.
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
  const isMissingStudent = incident?.incidentType === 'LOST_STUDENT'
  const [tab, setTab] = useState(isMissingStudent ? 'sop' : 'overview')

  useEffect(() => {
    setTab(incident?.incidentType === 'LOST_STUDENT' ? 'sop' : 'overview')
  }, [incident?.id, incident?.incidentType])

  if (!incident && !isLoading) return null

  const canAcknowledge = !readOnly && incident?.status === IncidentStatus.OPEN
  const canEscalate = !readOnly && incident?.status !== IncidentStatus.RESOLVED &&
    incident?.status !== IncidentStatus.CLOSED
  const canResolve = !readOnly && (incident?.status === IncidentStatus.ACKNOWLEDGED ||
    incident?.status === IncidentStatus.ESCALATED)
  const severityColor = incident
    ? INCIDENT_SEVERITY_COLORS[incident.severity] ?? '#9E9E9E'
    : '#9E9E9E'
  const evidenceCount = incident?.evidences?.length ?? 0

  return (
    <div style={styles.panel}>
      <div style={{ ...styles.panelHeader, borderLeft: `4px solid ${severityColor}` }}>
        <div style={{ flex: 1, minWidth: 0 }}>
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
        <button type="button" style={styles.closeBtn} onClick={onClose} aria-label="Đóng">✕</button>
      </div>

      {isLoading ? (
        <div style={styles.loading}>Đang tải chi tiết...</div>
      ) : incident ? (
        <>
          <div style={styles.stickyActions}>
            {!readOnly ? (
              <div style={styles.actionRow}>
                {canAcknowledge && (
                  <button type="button" style={styles.ackBtn} onClick={onAcknowledge}>
                    ✓ Tiếp nhận
                  </button>
                )}
                {canEscalate && (
                  <button type="button" style={styles.escalateBtn} onClick={onEscalate}>
                    ⬆ Leo thang
                  </button>
                )}
                {canResolve && (
                  <button type="button" style={styles.resolveBtn} onClick={onResolve}>
                    ✅ Giải quyết
                  </button>
                )}
              </div>
            ) : (
              <p style={styles.workflowHint}>
                Chỉ theo dõi trạng thái — không tiếp nhận / leo thang / giải quyết.
              </p>
            )}
            {!readOnly && incident.status === IncidentStatus.OPEN && (
              <p style={styles.workflowHintCompact}>
                Bước 1: <strong>Tiếp nhận</strong>, sau đó mới <strong>Giải quyết</strong>.
              </p>
            )}
          </div>

          <div style={styles.tabBar} role="tablist">
            <TabButton active={tab === 'overview'} onClick={() => setTab('overview')}>
              Tổng quan
            </TabButton>
            {isMissingStudent && (
              <TabButton active={tab === 'sop'} onClick={() => setTab('sop')}>
                SOP & liên hệ
              </TabButton>
            )}
            <TabButton active={tab === 'evidence'} onClick={() => setTab('evidence')}>
              Bằng chứng{evidenceCount ? ` (${evidenceCount})` : ''}
            </TabButton>
          </div>

          <div style={styles.body}>
            {tab === 'overview' && (
              <OverviewTab incident={incident} readOnly={readOnly} />
            )}
            {tab === 'sop' && isMissingStudent && (
              <OperationalContext context={incident.operationalContextSnapshot || {}} readOnly={readOnly} />
            )}
            {tab === 'evidence' && (
              <EvidenceTab incident={incident} />
            )}
          </div>
        </>
      ) : null}
    </div>
  )
}

function TabButton({ active, onClick, children }) {
  return (
    <button
      type="button"
      role="tab"
      aria-selected={active}
      onClick={onClick}
      style={{
        ...styles.tabBtn,
        color: active ? t.brand : t.text.secondary,
        borderBottom: active ? `2px solid ${t.brand}` : '2px solid transparent',
        fontWeight: active ? 700 : 600,
      }}
    >
      {children}
    </button>
  )
}

function OverviewTab({ incident, readOnly }) {
  return (
    <>
      <div style={styles.section}>
        <div style={styles.metaGrid}>
          <MetaItem icon="🕐" label="Thời gian xảy ra"
            value={incident.incidentTime
              ? new Date(incident.incidentTime).toLocaleString('vi-VN')
              : '—'} />
          <MetaItem icon="📍" label="Vị trí"
            value={incident.locationText ?? 'Không rõ'} />
          {incident.latitude && incident.longitude && !readOnly && (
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

      {incident.description && (
        <div style={styles.section}>
          <p style={styles.sectionTitle}>Mô tả sự cố</p>
          <p style={styles.description}>{incident.description}</p>
        </div>
      )}

      {(incident.affectedStudents?.length > 0 || incident.affectedStudentIds?.length > 0) && (
        <div style={styles.section}>
          <p style={styles.sectionTitle}>
            Học sinh liên quan ({incident.affectedStudents?.length || incident.affectedStudentIds?.length || 0})
          </p>
          <div style={styles.studentList}>
            {(incident.affectedStudents?.length
              ? incident.affectedStudents.map((student) => (
                  <span key={student.id} style={styles.studentChip} title={student.id}>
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

      {incident.resolutionNote && (
        <div style={styles.section}>
          <p style={styles.sectionTitle}>Ghi chú giải quyết</p>
          <div style={styles.resolutionBox}>{incident.resolutionNote}</div>
        </div>
      )}
    </>
  )
}

function EvidenceTab({ incident }) {
  return (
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
  )
}

function OperationalContext({ context, readOnly = false }) {
  const sop = context.fieldSop || {}
  const phoneTree = context.phoneTree || {}
  const teachers = Array.isArray(phoneTree.teachers) ? phoneTree.teachers : []
  const attendance = context.lastAttendance || {}
  const vehicle = context.vehicleAssignment || {}
  const vehicleLocation = context.vehicleLocation || {}
  const lastFix = vehicleLocation.lastLocation || {}
  const hasGuideFix = !readOnly && vehicleLocation.status === 'FOUND' && (lastFix.latitude != null || lastFix.lat != null)
  return (
    <>
      <div style={styles.section}>
        <p style={styles.sectionTitle}>SOP mất em</p>
        {sop.lastSeenPlace || sop.witnessName ? (
          <>
            <p style={styles.contextLine}>Chỗ thấy lần cuối: {sop.lastSeenPlace || '—'}</p>
            <p style={styles.contextLine}>Người chứng kiến: {sop.witnessName || '—'}</p>
            <p style={styles.contextLine}>
              Đã gọi trường: {sop.schoolCalled ? `Có${sop.schoolCalledAt ? ` · ${new Date(sop.schoolCalledAt).toLocaleString('vi-VN')}` : ''}` : 'Chưa'}
            </p>
            <p style={styles.contextLine}>
              Đã gọi PH: {sop.parentsCalled ? `Có${sop.parentsCalledAt ? ` · ${new Date(sop.parentsCalledAt).toLocaleString('vi-VN')}` : ''}` : 'Chưa'}
            </p>
          </>
        ) : (
          <p style={styles.contextHint}>Chưa có checklist SOP trên báo cáo.</p>
        )}
      </div>
      {!readOnly && (phoneTree.reminder || phoneTree.school || teachers.length > 0) ? (
        <div style={styles.phoneTree}>
          <p style={styles.sectionTitle}>Cây điện thoại</p>
          {phoneTree.reminder ? <p style={styles.contextHint}>{phoneTree.reminder}</p> : null}
          <p style={styles.contextLine}>
            Trường: {phoneTree.school?.name || '—'} · {phoneTree.school?.phone || '—'}
          </p>
          <p style={styles.contextLine}>
            Đại diện trường: {phoneTree.schoolRep?.name || '—'} · {phoneTree.schoolRep?.phone || '—'}
          </p>
          {teachers.map((teacher, index) => (
            <p key={`${teacher.phone}-${index}`} style={styles.contextLine}>
              {teacher.role || 'GV đoàn'}: {teacher.name || '—'} · {teacher.phone || '—'}
            </p>
          ))}
        </div>
      ) : null}
      {!readOnly ? (
        <div style={styles.section}>
          <p style={styles.sectionTitle}>Hiện trường</p>
          <p style={styles.contextLine}>Xe/nhóm: {vehicle.label || 'Chưa phân xe'}</p>
          <p style={styles.contextLine}>Điểm danh cuối: {attendance.checkpointName || 'Không có dữ liệu'}</p>
          <p style={styles.contextLine}>
            Vị trí HDV lúc báo cáo:{' '}
            {hasGuideFix
              ? `${lastFix.latitude ?? lastFix.lat}, ${lastFix.longitude ?? lastFix.lng}`
              : 'Không có dữ liệu'}
          </p>
        </div>
      ) : (
        <p style={styles.contextHint}>Nhà trường xem tóm tắt SOP, không theo dõi tìm kiếm trực tiếp.</p>
      )}
    </>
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
        <a href={evidence.fileUrl} target="_blank" rel="noreferrer" style={styles.fileLink}>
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
    width: '440px',
    minWidth: '400px',
    maxWidth: '480px',
    backgroundColor: t.surface.card,
    borderLeft: `1px solid ${t.border.default}`,
    display: 'flex',
    flexDirection: 'column',
    height: '100%',
    minHeight: 0,
    overflow: 'hidden',
  },
  panelHeader: {
    padding: '16px 18px 12px',
    borderBottom: `1px solid ${t.border.default}`,
    display: 'flex',
    gap: '12px',
    alignItems: 'flex-start',
    backgroundColor: t.surface.subtle,
    flexShrink: 0,
  },
  headerBadges: {
    display: 'flex', gap: '8px', flexWrap: 'wrap', marginBottom: '8px',
  },
  panelTitle: {
    color: t.text.primary, fontSize: '16px', fontWeight: 700,
    margin: '0 0 4px 0',
    overflow: 'hidden',
    textOverflow: 'ellipsis',
    display: '-webkit-box',
    WebkitLineClamp: 2,
    WebkitBoxOrient: 'vertical',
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
  stickyActions: {
    flexShrink: 0,
    padding: '12px 18px 0',
    backgroundColor: t.surface.card,
    borderBottom: `1px solid ${t.border.light || t.border.default}`,
  },
  actionRow: {
    display: 'flex', gap: '8px', flexWrap: 'wrap', marginBottom: '8px',
  },
  workflowHint: {
    color: t.text.secondary,
    fontSize: '12px',
    lineHeight: 1.5,
    margin: '0 0 12px 0',
    padding: '10px 12px',
    backgroundColor: '#FFFBEB',
    border: '1px solid #FDE68A',
    borderRadius: '8px',
  },
  workflowHintCompact: {
    color: t.text.secondary,
    fontSize: '12px',
    lineHeight: 1.45,
    margin: '0 0 10px 0',
  },
  tabBar: {
    display: 'flex',
    gap: '4px',
    padding: '0 12px',
    flexShrink: 0,
    borderBottom: `1px solid ${t.border.default}`,
    backgroundColor: t.surface.card,
  },
  tabBtn: {
    flex: 1,
    background: 'none',
    border: 'none',
    cursor: 'pointer',
    padding: '10px 8px',
    fontSize: '12px',
    whiteSpace: 'nowrap',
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
  body: {
    padding: '16px 18px 24px',
    flex: 1,
    minHeight: 0,
    overflowY: 'auto',
  },
  section: { marginBottom: '16px' },
  contextLine: { color: t.text.primary, fontSize: '13px', margin: '0 0 6px' },
  contextHint: { color: t.text.muted, fontSize: '12px', margin: '6px 0 0' },
  phoneTree: {
    margin: '0 0 16px',
    padding: '10px 12px',
    backgroundColor: '#FEF2F2',
    border: '1px solid #FECACA',
    borderRadius: '8px',
  },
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
