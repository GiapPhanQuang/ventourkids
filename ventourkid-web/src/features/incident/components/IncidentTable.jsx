import React, { useState } from 'react'
import { IncidentStatusBadge } from './IncidentStatusBadge'
import { IncidentSeverityChip } from './IncidentSeverityChip'
import { INCIDENT_TYPE_LABELS, IncidentStatus } from '../types/incident.types'

const COLUMN_WIDTHS = {
  type: '120px',
  severity: '110px',
  status: '130px',
  title: 'auto',
  location: '140px',
  time: '120px',
  students: '60px',
  actions: '180px',
}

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
        <p style={{ color: '#9CA3AF', marginTop: 12 }}>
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

  return (
    <tr
      style={{
        ...styles.bodyRow,
        borderLeft: isCritical ? '3px solid #9C27B0' : '3px solid transparent',
      }}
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
      <td style={{ ...styles.td, maxWidth: '240px' }}>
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
          {canAcknowledge && (
            <button
              style={styles.ackBtn}
              disabled={isAcknowledging}
              onClick={() => onAcknowledge?.(incident.id)}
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
    borderRadius: '12px',
    border: '1px solid #2D3047',
  },
  table: {
    width: '100%',
    borderCollapse: 'collapse',
    backgroundColor: '#1A1D27',
  },
  headerRow: {
    backgroundColor: '#13151F',
    borderBottom: '1px solid #2D3047',
  },
  bodyRow: {
    borderBottom: '1px solid #1E2130',
    cursor: 'pointer',
    transition: 'background 0.15s',
  },
  th: {
    padding: '12px 14px',
    fontSize: '12px',
    fontWeight: 600,
    color: '#9CA3AF',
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
    color: '#C4B5FD',
    backgroundColor: '#7C3AED22',
    padding: '2px 8px',
    borderRadius: '4px',
    whiteSpace: 'nowrap',
  },
  title: {
    color: '#F9FAFB',
    fontWeight: 500,
    display: '-webkit-box',
    WebkitLineClamp: 2,
    WebkitBoxOrient: 'vertical',
    overflow: 'hidden',
  },
  dimText: {
    color: '#6B7280',
    fontSize: '12px',
    whiteSpace: 'nowrap',
    overflow: 'hidden',
    textOverflow: 'ellipsis',
    maxWidth: '130px',
    display: 'block',
  },
  studentCount: {
    color: '#9CA3AF',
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
    color: '#34D399',
    backgroundColor: '#34D39922',
    border: '1px solid #34D39944',
    borderRadius: '6px',
    cursor: 'pointer',
    whiteSpace: 'nowrap',
  },
  detailBtn: {
    padding: '5px 10px',
    fontSize: '12px',
    fontWeight: 600,
    color: '#A78BFA',
    backgroundColor: '#7C3AED22',
    border: '1px solid #7C3AED44',
    borderRadius: '6px',
    cursor: 'pointer',
    whiteSpace: 'nowrap',
  },
  empty: {
    display: 'flex',
    flexDirection: 'column',
    alignItems: 'center',
    padding: '60px 20px',
    color: '#6B7280',
    backgroundColor: '#1A1D27',
    borderRadius: '12px',
    border: '1px solid #2D3047',
  },
}
