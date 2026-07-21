import React from 'react'
import { INCIDENT_SEVERITY_LABELS, INCIDENT_SEVERITY_COLORS } from '../types/incident.types'

/**
 * IncidentSeverityChip — Color-coded chip for incident severity level.
 *
 * @param {{ severity: string, size?: 'sm'|'md' }} props
 */
export function IncidentSeverityChip({ severity, size = 'md' }) {
  const label = INCIDENT_SEVERITY_LABELS[severity] ?? severity
  const color = INCIDENT_SEVERITY_COLORS[severity] ?? '#9E9E9E'
  const padding = size === 'sm' ? '2px 8px' : '4px 12px'
  const fontSize = size === 'sm' ? '11px' : '12px'

  return (
    <span
      style={{
        display: 'inline-flex',
        alignItems: 'center',
        gap: '4px',
        padding,
        borderRadius: '6px',
        fontSize,
        fontWeight: 700,
        color,
        backgroundColor: `${color}20`,
        border: `1px solid ${color}44`,
        whiteSpace: 'nowrap',
      }}
    >
      <span
        style={{
          width: 6,
          height: 6,
          borderRadius: '50%',
          backgroundColor: color,
          display: 'inline-block',
          flexShrink: 0,
        }}
      />
      {label}
    </span>
  )
}
