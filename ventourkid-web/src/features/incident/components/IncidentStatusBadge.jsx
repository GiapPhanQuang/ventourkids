import React from 'react'
import { INCIDENT_STATUS_LABELS, INCIDENT_STATUS_COLORS } from '../types/incident.types'

/**
 * IncidentStatusBadge — Color-coded chip for incident lifecycle status.
 * Used in list tables and detail panels.
 *
 * @param {{ status: string, size?: 'sm'|'md' }} props
 */
export function IncidentStatusBadge({ status, size = 'md' }) {
  const label = INCIDENT_STATUS_LABELS[status] ?? status
  const color = INCIDENT_STATUS_COLORS[status] ?? '#9E9E9E'

  const padding = size === 'sm' ? '2px 8px' : '4px 12px'
  const fontSize = size === 'sm' ? '11px' : '12px'

  return (
    <span
      style={{
        display: 'inline-flex',
        alignItems: 'center',
        padding,
        borderRadius: '20px',
        fontSize,
        fontWeight: 700,
        color,
        backgroundColor: `${color}22`,
        border: `1px solid ${color}55`,
        whiteSpace: 'nowrap',
      }}
    >
      {label}
    </span>
  )
}
