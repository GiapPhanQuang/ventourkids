import { useState } from 'react'
import { IncidentStatusBadge } from './IncidentStatusBadge'
import { IncidentSeverityChip } from './IncidentSeverityChip'
import { INCIDENT_TYPE_LABELS, IncidentStatus, REPORTER_ROLE_LABELS } from '../types/incident.types'
import { incidentTheme as t } from '../incidentTheme'

/**
 * IncidentTable — Sortable data table for the Tour Manager incident list.
 *
 * Displays: type · severity · status · title · location · time · affected count · actions.
 * Quick-acknowledge inline button per row.
 *
 * @param {{
 *   incidents: Array,
 *   onAcknowledge: (id: string) => void,
 *   onSelectIncident: (incident: Object) => void,
 *   isAcknowledging: boolean
 * }} props
 */
export function IncidentTable({
  incidents = [],
  onAcknowledge,
  onSelectIncident,
  isAcknowledging = false,
}) {
  const [sortField, setSortField] = useState('createdAt')
  const [sortDir, setSortDir] = useState('desc')

  const toggleSort = (field) => {
    if (sortField === field) {
      setSortDir((d) => (d === 'asc' ? 'desc' : 'asc'))
    } else {
      setSortField(field)
      setSortDir('desc')
    }
  }

  const sorted = [...incidents].sort((a, b) => {
    const av = a[sortField]
    const bv = b[sortField]
    if (!av || !bv) return 0
    return sortDir === 'asc'
      ? String(av).localeCompare(String(bv))
      : String(bv).localeCompare(String(av))
  })

  if (sorted.length === 0) {
    return (
      <div style={styles.empty}>
        <span style={{ fontSize: 40 }}>✅</span>
        <p style={{ color: t.text.secondary, marginTop: 12 }}>
          Không có sự cố nào phù hợp với bộ lọc
        </p>
      </div>
    )
  }

  return (
    <div style={styles.wrapper}>
      <table style={styles.table}>
        <thead>
          <tr style={styles.headerRow}>
            {[
              { key: 'incidentType', label: 'Loại' },
              { key: 'severity', label: 'Mức độ' },
              { key: 'status', label: 'Trạng thái' },
              { key: 'tourName', label: 'Chuyến tour' },
              { key: 'reporterName', label: 'Người báo cáo' },
              { key: 'title', label: 'Tiêu đề' },
              { key: 'locationText', label: 'Vị trí' },
              { key: 'incidentTime', label: 'Thời gian' },
              { key: 'affectedStudentCount', label: 'HS' },
              { key: null, label: 'Hành động' },
            ].map(({ key, label }) => (
              <th
                key={label}
                style={{
                  ...styles.th,
                  cursor: key ? 'pointer' : 'default',
                }}
                onClick={() => key && toggleSort(key)}
              >
                {label}
                {key && sortField === key && (
                  <span style={{ marginLeft: 4 }}>
                    {sortDir === 'asc' ? '↑' : '↓'}
                  </span>
                )}
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {sorted.map((incident) => (
            <IncidentRow
              key={incident.id}
              incident={incident}
              onAcknowledge={onAcknowledge}
              onSelect={onSelectIncident}
              isAcknowledging={isAcknowledging}
            />
          ))}
        </tbody>
      </table>
    </div>
  )
}

function IncidentRow({ incident, onAcknowledge, onSelect, isAcknowledging }) {
  const [hovered, setHovered] = useState(false)
  const time = incident.incidentTime
    ? new Date(incident.incidentTime).toLocaleString('vi-VN', {
        day: '2-digit',
        month: '2-digit',
        hour: '2-digit',
        minute: '2-digit',
      })
    : '—'

  const canAcknowledge = incident.status === IncidentStatus.OPEN
  const isCritical = incident.severity === 'CRITICAL'
  const reporterRole = REPORTER_ROLE_LABELS[incident.reporterRole] ?? incident.reporterRole ?? '—'
  const tourLine = incident.tourName ?? 'Chuyến đi'
  const schoolLine = incident.schoolName ? ` • ${incident.schoolName}` : ''

  return (
    <tr
      style={{
        ...styles.bodyRow,
        backgroundColor: hovered ? t.surface.subtle : '#FFFFFF',
        borderLeft: isCritical ? '3px solid #9333EA' : '3px solid transparent',
      }}
      onMouseEnter={() => setHovered(true)}
      onMouseLeave={() => setHovered(false)}
      onClick={() => onSelect?.(incident)}
    >
      <td style={styles.td}>
        <span style={styles.typeTag}>
          {INCIDENT_TYPE_LABELS[incident.incidentType] ?? incident.incidentType}
        </span>
      </td>
      <td style={styles.td}>
        <IncidentSeverityChip severity={incident.severity} size="sm" />
      </td>
      <td style={styles.td}>
        <IncidentStatusBadge status={incident.status} size="sm" />
      </td>
      <td style={{ ...styles.td, maxWidth: '220px' }}>
        <span style={styles.tourName} title={`${tourLine}${schoolLine}`}>
          {tourLine}
        </span>
        {incident.schoolName && (
          <span style={styles.schoolName}>{incident.schoolName}</span>
        )}
      </td>
      <td style={{ ...styles.td, maxWidth: '180px' }}>
        <span style={styles.reporterName}>{incident.reporterName ?? '—'}</span>
        <span style={styles.reporterRole}>{reporterRole}</span>
      </td>
      <td style={{ ...styles.td, maxWidth: '200px' }}>
        <span style={styles.title} title={incident.title}>
          {incident.title}
        </span>
      </td>
      <td style={styles.td}>
        <span style={styles.dimText}>
          {incident.locationText ?? '—'}
        </span>
      </td>
      <td style={styles.td}>
        <span style={styles.dimText}>{time}</span>
      </td>
      <td style={{ ...styles.td, textAlign: 'center' }}>
        <span style={styles.studentCount}>
          {incident.affectedStudentCount ?? 0}
        </span>
      </td>
      <td style={styles.td} onClick={(e) => e.stopPropagation()}>
        <div style={styles.actions}>
          {canAcknowledge && onAcknowledge && (
            <button
              style={styles.ackBtn}
              disabled={isAcknowledging}
              onClick={() => onAcknowledge(incident.id)}
            >
              ✓ Tiếp nhận
            </button>
          )}
          <button
            style={styles.detailBtn}
            onClick={() => onSelect?.(incident)}
          >
            Chi tiết →
          </button>
        </div>
      </td>
    </tr>
  )
}

const styles = {
  wrapper: {
    overflowX: 'auto',
  },
  table: {
    width: '100%',
    borderCollapse: 'collapse',
    backgroundColor: t.surface.card,
  },
  headerRow: {
    backgroundColor: t.surface.tableHead,
    borderBottom: `1px solid ${t.border.default}`,
  },
  bodyRow: {
    borderBottom: `1px solid ${t.border.light}`,
    cursor: 'pointer',
    transition: 'background 0.15s',
  },
  th: {
    padding: '12px 14px',
    fontSize: '12px',
    fontWeight: 600,
    color: t.text.muted,
    textAlign: 'left',
    textTransform: 'uppercase',
    letterSpacing: '0.05em',
    userSelect: 'none',
  },
  td: {
    padding: '12px 14px',
    fontSize: '13px',
    verticalAlign: 'middle',
  },
  typeTag: {
    fontSize: '12px',
    color: '#6D28D9',
    backgroundColor: '#EDE9FE',
    padding: '2px 8px',
    borderRadius: '4px',
    whiteSpace: 'nowrap',
  },
  title: {
    color: t.text.primary,
    fontWeight: 500,
    display: '-webkit-box',
    WebkitLineClamp: 2,
    WebkitBoxOrient: 'vertical',
    overflow: 'hidden',
  },
  tourName: {
    color: t.text.primary,
    fontWeight: 600,
    fontSize: '13px',
    display: 'block',
    overflow: 'hidden',
    textOverflow: 'ellipsis',
    whiteSpace: 'nowrap',
  },
  schoolName: {
    color: t.text.muted,
    fontSize: '11px',
    display: 'block',
    marginTop: '2px',
    overflow: 'hidden',
    textOverflow: 'ellipsis',
    whiteSpace: 'nowrap',
  },
  reporterName: {
    color: t.text.primary,
    fontWeight: 600,
    fontSize: '13px',
    display: 'block',
  },
  reporterRole: {
    color: t.text.muted,
    fontSize: '11px',
    display: 'block',
    marginTop: '2px',
  },
  dimText: {
    color: t.text.secondary,
    fontSize: '12px',
    whiteSpace: 'nowrap',
    overflow: 'hidden',
    textOverflow: 'ellipsis',
    maxWidth: '130px',
    display: 'block',
  },
  studentCount: {
    color: t.text.secondary,
    fontSize: '13px',
    fontWeight: 600,
  },
  actions: {
    display: 'flex',
    gap: '6px',
    flexWrap: 'wrap',
  },
  ackBtn: {
    padding: '5px 10px',
    fontSize: '12px',
    fontWeight: 600,
    color: '#059669',
    backgroundColor: '#ECFDF5',
    border: '1px solid #A7F3D0',
    borderRadius: '6px',
    cursor: 'pointer',
    whiteSpace: 'nowrap',
  },
  detailBtn: {
    padding: '5px 10px',
    fontSize: '12px',
    fontWeight: 600,
    color: '#6D28D9',
    backgroundColor: '#EDE9FE',
    border: '1px solid #DDD6FE',
    borderRadius: '6px',
    cursor: 'pointer',
    whiteSpace: 'nowrap',
  },
  empty: {
    display: 'flex',
    flexDirection: 'column',
    alignItems: 'center',
    padding: '60px 20px',
    color: t.text.secondary,
    backgroundColor: t.surface.card,
    borderRadius: '12px',
  },
}
