import { useState } from 'react'
import { useIncidentStatistics } from '../hooks/useIncidentStatistics'
import {
  INCIDENT_SEVERITY_COLORS,
  INCIDENT_SEVERITY_LABELS,
  INCIDENT_STATUS_COLORS,
  INCIDENT_STATUS_LABELS,
  INCIDENT_TYPE_LABELS,
} from '../types/incident.types'
import { incidentTheme as t } from '../incidentTheme'

/**
 * W-INC-03 Incident Statistics Page (UC-INC-06).
 *
 * Aggregated breakdown by: status, severity, type, avg resolution time.
 * Pure CSS bar charts — no chart library dependency.
 */
export default function IncidentStatisticsPage() {
  const [tourId] = useState(null)
  const { data: stats, isLoading, isError } = useIncidentStatistics(tourId)

  if (isLoading) {
    return <div style={styles.center}>Đang tải thống kê...</div>
  }
  if (isError) {
    return (
      <div style={{ ...styles.center, color: '#F87171' }}>
        ❌ Không thể tải thống kê
      </div>
    )
  }

  const avgHours = stats.avgResolutionMinutes
    ? (stats.avgResolutionMinutes / 60).toFixed(1)
    : '—'

  return (
    <div style={styles.root}>
      {/* ── Header ──────────────────────────────────────────────────── */}
      <div style={styles.header}>
        <div>
          <p style={styles.eyebrow}>Quản lý tour</p>
          <h1 style={styles.title}>Thống kê sự cố</h1>
          <p style={styles.subtitle}>
            Tổng quan về các sự cố xảy ra trong chuyến tham quan (UC-INC-06)
          </p>
        </div>
      </div>

      {/* ── Top KPI cards ────────────────────────────────────────────── */}
      <div style={styles.kpiRow}>
        <KpiCard
          value={stats.totalIncidents}
          label="Tổng sự cố"
          color="#7C3AED"
          icon="📋"
        />
        <KpiCard
          value={stats.countBySeverity?.CRITICAL ?? 0}
          label="Sự cố khẩn cấp"
          color="#9C27B0"
          icon="⚠"
        />
        <KpiCard
          value={stats.countByStatus?.OPEN ?? 0}
          label="Chưa tiếp nhận"
          color="#2196F3"
          icon="🔔"
        />
        <KpiCard
          value={`${avgHours}h`}
          label="Thời gian giải quyết TB"
          color="#10B981"
          icon="⏱"
        />
      </div>

      {/* ── Charts row ───────────────────────────────────────────────── */}
      <div style={styles.chartsRow}>
        <BarChart
          title="Theo trạng thái"
          data={stats.countByStatus ?? {}}
          labelMap={INCIDENT_STATUS_LABELS}
          colorMap={INCIDENT_STATUS_COLORS}
        />
        <BarChart
          title="Theo mức độ nghiêm trọng"
          data={stats.countBySeverity ?? {}}
          labelMap={INCIDENT_SEVERITY_LABELS}
          colorMap={INCIDENT_SEVERITY_COLORS}
        />
        <BarChart
          title="Theo loại sự cố"
          data={stats.countByType ?? {}}
          labelMap={INCIDENT_TYPE_LABELS}
          colorMap={{}}
          defaultColor="#7C3AED"
        />
      </div>
    </div>
  )
}

// ─── Sub-components ───────────────────────────────────────────────────────────

function KpiCard({ value, label, color, icon }) {
  return (
    <div style={styles.kpiCard}>
      <span style={{ fontSize: 28 }}>{icon}</span>
      <div style={{ ...styles.kpiValue, color }}>{value}</div>
      <div style={styles.kpiLabel}>{label}</div>
    </div>
  )
}

/**
 * Pure CSS horizontal bar chart.
 */
function BarChart({ title, data, labelMap, colorMap, defaultColor = '#6B7280' }) {
  const entries = Object.entries(data).sort(([, a], [, b]) => b - a)
  const max = Math.max(...entries.map(([, v]) => v), 1)

  return (
    <div style={styles.chartCard}>
      <p style={styles.chartTitle}>{title}</p>
      {entries.length === 0 ? (
        <p style={{ color: t.text.secondary, fontSize: '13px' }}>Không có dữ liệu</p>
      ) : (
        <div style={styles.chartBars}>
          {entries.map(([key, count]) => {
            const color = colorMap[key] ?? defaultColor
            const pct = (count / max) * 100
            const label = labelMap[key] ?? key
            return (
              <div key={key} style={styles.barRow}>
                <span style={styles.barLabel} title={label}>
                  {label}
                </span>
                <div style={styles.barTrack}>
                  <div
                    style={{
                      ...styles.barFill,
                      width: `${pct}%`,
                      backgroundColor: color,
                    }}
                  />
                </div>
                <span style={{ ...styles.barCount, color }}>{count}</span>
              </div>
            )
          })}
        </div>
      )}
    </div>
  )
}

const styles = {
  root: {
    ...t.page,
    padding: '0',
  },
  center: {
    display: 'flex', alignItems: 'center', justifyContent: 'center',
    height: '100%', color: t.text.secondary, fontSize: '14px',
  },
  header: {
    display: 'flex',
    justifyContent: 'space-between',
    alignItems: 'flex-start',
    borderBottom: `1px solid ${t.border.default}`,
    paddingBottom: '24px',
  },
  eyebrow: {
    color: t.text.muted,
    fontSize: '12px',
    fontWeight: 600,
    textTransform: 'uppercase',
    letterSpacing: '0.05em',
    margin: '0 0 4px 0',
  },
  title: { color: t.text.primary, fontSize: '28px', fontWeight: 700, margin: '0 0 4px 0' },
  subtitle: { color: t.text.secondary, fontSize: '14px', margin: 0 },
  kpiRow: { display: 'grid', gridTemplateColumns: 'repeat(4, 1fr)', gap: '16px' },
  kpiCard: {
    backgroundColor: t.surface.card,
    border: `1px solid ${t.border.default}`,
    borderRadius: '12px',
    padding: '20px',
    display: 'flex',
    flexDirection: 'column',
    gap: '8px',
    boxShadow: '0 1px 2px rgba(0,0,0,0.04)',
  },
  kpiValue: { fontSize: '40px', fontWeight: 800, lineHeight: 1 },
  kpiLabel: { color: t.text.secondary, fontSize: '12px', fontWeight: 600 },
  chartsRow: { display: 'grid', gridTemplateColumns: 'repeat(3, 1fr)', gap: '16px' },
  chartCard: {
    backgroundColor: t.surface.card,
    border: `1px solid ${t.border.default}`,
    borderRadius: '12px',
    padding: '20px',
    boxShadow: '0 1px 2px rgba(0,0,0,0.04)',
  },
  chartTitle: {
    color: t.text.muted, fontSize: '12px', fontWeight: 700,
    textTransform: 'uppercase', letterSpacing: '0.05em',
    margin: '0 0 16px 0',
  },
  chartBars: { display: 'flex', flexDirection: 'column', gap: '12px' },
  barRow: { display: 'grid', gridTemplateColumns: '120px 1fr 40px', alignItems: 'center', gap: '10px' },
  barLabel: {
    color: t.text.secondary, fontSize: '12px',
    overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap',
  },
  barTrack: {
    height: '8px', backgroundColor: '#F3F4F6', borderRadius: '4px', overflow: 'hidden',
  },
  barFill: {
    height: '100%', borderRadius: '4px', transition: 'width 0.5s ease',
  },
  barCount: { fontSize: '12px', fontWeight: 700, textAlign: 'right' },
}
