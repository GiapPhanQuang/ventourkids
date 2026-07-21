import React, { useState } from 'react'
import { useIncidents } from '../hooks/useIncidents'
import { useIncidentDetail } from '../hooks/useIncidentDetail'
import { useIncidentActions } from '../hooks/useIncidentActions'
import { IncidentTable } from '../components/IncidentTable'
import { IncidentDetailPanel } from '../components/IncidentDetailPanel'
import { EscalateIncidentModal } from '../components/EscalateIncidentModal'
import { ResolveIncidentModal } from '../components/ResolveIncidentModal'
import { IncidentStatus, IncidentSeverity, INCIDENT_STATUS_LABELS } from '../types/incident.types'

/**
 * W-INC-01 Incident Management Page — Tour Manager Web Dashboard.
 *
 * Layout: filter bar + table + right-side detail panel.
 * Covers UC-INC-03, UC-INC-04, UC-INC-05.
 */
export default function IncidentManagementPage() {
  const [filters, setFilters] = useState({ tourId: null, status: null })
  const [selectedIncident, setSelectedIncident] = useState(null)
  const [showEscalate, setShowEscalate] = useState(false)
  const [showResolve, setShowResolve] = useState(false)

  const { data: incidents = [], isLoading, isError } = useIncidents(filters)
  const { data: incidentDetail, isLoading: isLoadingDetail } = useIncidentDetail(
    selectedIncident?.id ?? null
  )
  const { acknowledge, escalate, resolve } = useIncidentActions()

  // ── Summary counters ────────────────────────────────────────────────────
  const openCount = incidents.filter((i) => i.status === IncidentStatus.OPEN).length
  const criticalCount = incidents.filter((i) => i.severity === IncidentSeverity.CRITICAL).length
  const escalatedCount = incidents.filter((i) => i.status === IncidentStatus.ESCALATED).length

  const handleAcknowledge = (incidentId) => {
    acknowledge.mutate(incidentId, {
      onSuccess: () => {
        // Detail auto-refreshes via cache invalidation
      },
    })
  }

  const handleEscalate = async (incidentId, payload) => {
    await escalate.mutateAsync({ incidentId, payload })
    setShowEscalate(false)
  }

  const handleResolve = async (incidentId, payload) => {
    await resolve.mutateAsync({ incidentId, payload })
    setShowResolve(false)
  }

  return (
    <div style={styles.root}>
      {/* ── Page header ─────────────────────────────────────────────── */}
      <div style={styles.header}>
        <div>
          <h1 style={styles.pageTitle}>Quản lý sự cố</h1>
          <p style={styles.subtitle}>
            Theo dõi, tiếp nhận và giải quyết sự cố trong các chuyến tham quan
          </p>
        </div>
        <div style={styles.liveTag}>
          <span style={styles.liveDot} />
          Cập nhật mỗi 30s
        </div>
      </div>

      {/* ── Summary cards ────────────────────────────────────────────── */}
      <div style={styles.statsRow}>
        <StatCard
          label="Tổng sự cố"
          value={incidents.length}
          color="#7C3AED"
          icon="📋"
        />
        <StatCard
          label="Chưa tiếp nhận"
          value={openCount}
          color="#2196F3"
          icon="🔔"
          alert={openCount > 0}
        />
        <StatCard
          label="Đã leo thang"
          value={escalatedCount}
          color="#F44336"
          icon="⬆"
          alert={escalatedCount > 0}
        />
        <StatCard
          label="Khẩn cấp"
          value={criticalCount}
          color="#9C27B0"
          icon="⚠"
          alert={criticalCount > 0}
        />
      </div>

      {/* ── Filter bar ───────────────────────────────────────────────── */}
      <div style={styles.filterBar}>
        <span style={styles.filterLabel}>Lọc theo trạng thái:</span>
        <div style={styles.filterChips}>
          <FilterChip
            label="Tất cả"
            active={!filters.status}
            onClick={() => setFilters((f) => ({ ...f, status: null }))}
          />
          {Object.values(IncidentStatus).map((s) => (
            <FilterChip
              key={s}
              label={INCIDENT_STATUS_LABELS[s]}
              active={filters.status === s}
              onClick={() => setFilters((f) => ({ ...f, status: s }))}
            />
          ))}
        </div>
      </div>

      {/* ── Main content: table + detail panel ───────────────────────── */}
      <div style={styles.content}>
        <div style={styles.tableArea}>
          {isError ? (
            <div style={styles.errorBox}>
              ❌ Không thể tải danh sách sự cố. Vui lòng thử lại.
            </div>
          ) : isLoading ? (
            <div style={styles.loadingBox}>Đang tải dữ liệu...</div>
          ) : (
            <IncidentTable
              incidents={incidents}
              onAcknowledge={handleAcknowledge}
              onSelectIncident={setSelectedIncident}
              isAcknowledging={acknowledge.isPending}
            />
          )}
        </div>

        {selectedIncident && (
          <IncidentDetailPanel
            incident={incidentDetail ?? selectedIncident}
            isLoading={isLoadingDetail}
            onClose={() => setSelectedIncident(null)}
            onAcknowledge={() => handleAcknowledge(selectedIncident.id)}
            onEscalate={() => setShowEscalate(true)}
            onResolve={() => setShowResolve(true)}
          />
        )}
      </div>

      {/* ── Modals ──────────────────────────────────────────────────── */}
      {showEscalate && selectedIncident && (
        <EscalateIncidentModal
          incidentId={selectedIncident.id}
          currentSeverity={incidentDetail?.severity ?? selectedIncident.severity}
          onClose={() => setShowEscalate(false)}
          onSubmit={handleEscalate}
          isLoading={escalate.isPending}
        />
      )}

      {showResolve && selectedIncident && (
        <ResolveIncidentModal
          incidentId={selectedIncident.id}
          incidentTitle={incidentDetail?.title ?? selectedIncident.title}
          onClose={() => setShowResolve(false)}
          onSubmit={handleResolve}
          isLoading={resolve.isPending}
        />
      )}
    </div>
  )
}

// ─── Sub-components ───────────────────────────────────────────────────────────

function StatCard({ label, value, color, icon, alert = false }) {
  return (
    <div style={{
      ...styles.statCard,
      borderColor: alert ? `${color}55` : '#2D3047',
      boxShadow: alert ? `0 0 16px ${color}22` : 'none',
    }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
        <span style={{ fontSize: 24 }}>{icon}</span>
        {alert && <span style={{ ...styles.alertPulse, backgroundColor: color }} />}
      </div>
      <div style={{ ...styles.statValue, color }}>{value}</div>
      <div style={styles.statLabel}>{label}</div>
    </div>
  )
}

function FilterChip({ label, active, onClick }) {
  return (
    <button
      onClick={onClick}
      style={{
        ...styles.chip,
        backgroundColor: active ? '#7C3AED' : 'transparent',
        color: active ? '#fff' : '#9CA3AF',
        border: active ? '1px solid #7C3AED' : '1px solid #2D3047',
      }}
    >
      {label}
    </button>
  )
}

const styles = {
  root: {
    display: 'flex', flexDirection: 'column',
    height: '100%', backgroundColor: '#0F1117',
    padding: '24px', gap: '20px', overflowY: 'auto',
  },
  header: {
    display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start',
  },
  pageTitle: {
    color: '#F9FAFB', fontSize: '24px', fontWeight: 800, margin: '0 0 4px 0',
  },
  subtitle: { color: '#6B7280', fontSize: '14px', margin: 0 },
  liveTag: {
    display: 'flex', alignItems: 'center', gap: '8px',
    color: '#34D399', fontSize: '12px', fontWeight: 600,
    backgroundColor: '#34D39922', border: '1px solid #34D39944',
    padding: '6px 12px', borderRadius: '20px',
  },
  liveDot: {
    width: 8, height: 8, borderRadius: '50%',
    backgroundColor: '#34D399',
    animation: 'pulse 2s infinite',
    display: 'inline-block',
  },
  statsRow: {
    display: 'grid', gridTemplateColumns: 'repeat(4, 1fr)', gap: '16px',
  },
  statCard: {
    backgroundColor: '#1A1D27', border: '1px solid #2D3047',
    borderRadius: '12px', padding: '16px', transition: 'all 0.2s',
  },
  statValue: { fontSize: '36px', fontWeight: 800, margin: '8px 0 4px' },
  statLabel: { color: '#6B7280', fontSize: '12px', fontWeight: 600 },
  alertPulse: {
    width: 8, height: 8, borderRadius: '50%', display: 'inline-block',
  },
  filterBar: {
    display: 'flex', alignItems: 'center', gap: '12px', flexWrap: 'wrap',
  },
  filterLabel: { color: '#6B7280', fontSize: '13px', fontWeight: 600 },
  filterChips: { display: 'flex', gap: '8px', flexWrap: 'wrap' },
  chip: {
    padding: '6px 14px', borderRadius: '20px',
    fontSize: '12px', fontWeight: 600, cursor: 'pointer',
    transition: 'all 0.15s',
  },
  content: {
    display: 'flex', gap: '0', flex: 1,
    borderRadius: '12px', overflow: 'hidden',
    border: '1px solid #2D3047',
    minHeight: 0,
  },
  tableArea: { flex: 1, overflowY: 'auto' },
  errorBox: {
    padding: '24px', color: '#F87171', backgroundColor: '#1A1D27', textAlign: 'center',
  },
  loadingBox: {
    padding: '24px', color: '#6B7280', backgroundColor: '#1A1D27', textAlign: 'center',
  },
}
