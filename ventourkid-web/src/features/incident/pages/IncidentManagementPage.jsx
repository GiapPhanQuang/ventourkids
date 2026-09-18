import { useEffect, useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import {
  Box,
  Chip,
  Grid,
  Paper,
  Stack,
  Typography,
} from '@mui/material'
import AssignmentOutlinedIcon from '@mui/icons-material/AssignmentOutlined'
import NotificationsNoneOutlinedIcon from '@mui/icons-material/NotificationsNoneOutlined'
import TrendingUpOutlinedIcon from '@mui/icons-material/TrendingUpOutlined'
import WarningAmberOutlinedIcon from '@mui/icons-material/WarningAmberOutlined'

import PageHeader from '../../../shared/components/ui/PageHeader'
import { useAuthStore } from '../../auth/store/authStore'
import { hasAnyPermission, PERMISSIONS } from '../../auth/accessControl'
import { useIncidents } from '../hooks/useIncidents'
import { useIncidentDetail } from '../hooks/useIncidentDetail'
import { useIncidentActions } from '../hooks/useIncidentActions'
import { IncidentTable } from '../components/IncidentTable'
import { IncidentDetailPanel } from '../components/IncidentDetailPanel'
import { EscalateIncidentModal } from '../components/EscalateIncidentModal'
import { ResolveIncidentModal } from '../components/ResolveIncidentModal'
import { IncidentStatus, IncidentSeverity, INCIDENT_STATUS_LABELS } from '../types/incident.types'
import { incidentTheme as t } from '../incidentTheme'

export default function IncidentManagementPage() {
  const user = useAuthStore((s) => s.user)
  const canManage = hasAnyPermission(user, [PERMISSIONS.INCIDENT_MANAGE])
  const [searchParams] = useSearchParams()
  const deepLinkId = searchParams.get('incidentId')
  const [filters, setFilters] = useState({ tourId: null, status: null })
  const [selectedIncident, setSelectedIncident] = useState(null)
  const [showEscalate, setShowEscalate] = useState(false)
  const [showResolve, setShowResolve] = useState(false)

  const { data: incidents = [], isLoading, isError, refetch, isFetching } = useIncidents(filters)
  const { data: incidentDetail, isLoading: isLoadingDetail } = useIncidentDetail(
    selectedIncident?.id ?? null
  )
  const { acknowledge, escalate, resolve } = useIncidentActions()

  useEffect(() => {
    if (!deepLinkId) return
    const match = incidents.find((row) => String(row.id) === String(deepLinkId))
    setSelectedIncident(match || { id: deepLinkId })
  }, [deepLinkId, incidents])

  const openCount = incidents.filter((i) => i.status === IncidentStatus.OPEN).length
  const criticalCount = incidents.filter((i) => i.severity === IncidentSeverity.CRITICAL).length
  const escalatedCount = incidents.filter((i) => i.status === IncidentStatus.ESCALATED).length

  const metrics = [
    {
      label: 'Tổng sự cố',
      value: incidents.length,
      helper: 'Tất cả báo cáo trong hệ thống',
      color: '#7C3AED',
      tint: '#F5F3FF',
      icon: AssignmentOutlinedIcon,
    },
    {
      label: 'Chưa tiếp nhận',
      value: openCount,
      helper: openCount > 0 ? 'Cần xử lý ngay' : 'Không có sự cố mới',
      color: '#2563EB',
      tint: '#EFF6FF',
      icon: NotificationsNoneOutlinedIcon,
      highlight: openCount > 0,
    },
    {
      label: 'Đã leo thang',
      value: escalatedCount,
      helper: escalatedCount > 0 ? 'Đang theo dõi sát' : 'Chưa có leo thang',
      color: '#DC2626',
      tint: '#FEF2F2',
      icon: TrendingUpOutlinedIcon,
      highlight: escalatedCount > 0,
    },
    {
      label: 'Khẩn cấp',
      value: criticalCount,
      helper: criticalCount > 0 ? 'Ưu tiên cao nhất' : 'Không có sự cố khẩn',
      color: '#9333EA',
      tint: '#FAF5FF',
      icon: WarningAmberOutlinedIcon,
      highlight: criticalCount > 0,
    },
  ]

  const handleAcknowledge = (incidentId) => {
    acknowledge.mutate(incidentId)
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
    <Box>
      <PageHeader
        eyebrow="Vận hành"
        title="Quản lý sự cố"
        description="Theo dõi, tiếp nhận và giải quyết sự cố trong các chuyến tham quan"
        onRefresh={() => refetch()}
        refreshing={isFetching}
        actions={(
          <Chip
            size="small"
            label="Cập nhật mỗi 30s"
            sx={{
              bgcolor: '#ECFDF5',
              color: '#059669',
              border: '1px solid #A7F3D0',
              fontWeight: 600,
            }}
          />
        )}
      />

      <Grid container spacing={2} sx={{ mb: 3 }}>
        {metrics.map((metric) => (
          <Grid key={metric.label} size={{ xs: 12, sm: 6, lg: 3 }}>
            <MetricCard metric={metric} />
          </Grid>
        ))}
      </Grid>

      <Stack direction="row" spacing={1} alignItems="center" flexWrap="wrap" useFlexGap sx={{ mb: 2 }}>
        <Typography variant="body2" color="text.secondary" sx={{ fontWeight: 600, mr: 0.5 }}>
          Lọc theo trạng thái:
        </Typography>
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
      </Stack>

      <Paper
        elevation={0}
        sx={{
          display: 'flex',
          alignItems: 'stretch',
          border: '1px solid',
          borderColor: 'divider',
          borderRadius: 3,
          overflow: 'hidden',
          minHeight: 480,
          height: 'calc(100vh - 280px)',
        }}
      >
        <Box sx={{ flex: 1, overflow: 'auto' }}>
          {isError ? (
            <Box sx={{ p: 3, textAlign: 'center', color: 'error.main' }}>
              Không thể tải danh sách sự cố. Vui lòng thử lại.
            </Box>
          ) : isLoading ? (
            <Box sx={{ p: 3, textAlign: 'center', color: 'text.secondary' }}>
              Đang tải dữ liệu...
            </Box>
          ) : (
            <IncidentTable
              incidents={incidents}
              onAcknowledge={canManage ? handleAcknowledge : undefined}
              onSelectIncident={setSelectedIncident}
              isAcknowledging={acknowledge.isPending}
            />
          )}
        </Box>

        {selectedIncident && (
          <IncidentDetailPanel
            incident={incidentDetail ?? selectedIncident}
            isLoading={isLoadingDetail}
            readOnly={!canManage}
            onClose={() => setSelectedIncident(null)}
            onAcknowledge={() => handleAcknowledge(selectedIncident.id)}
            onEscalate={() => setShowEscalate(true)}
            onResolve={() => setShowResolve(true)}
          />
        )}
      </Paper>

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
    </Box>
  )
}

function MetricCard({ metric }) {
  const Icon = metric.icon

  return (
    <Paper
      elevation={0}
      sx={{
        width: '100%',
        border: '1px solid',
        borderColor: metric.highlight ? `${metric.color}44` : 'divider',
        bgcolor: 'background.paper',
        p: 2.25,
        boxShadow: metric.highlight ? `0 0 0 1px ${metric.color}22` : 'none',
      }}
    >
      <Stack direction="row" spacing={2} justifyContent="space-between">
        <Box>
          <Typography color="text.secondary" variant="body2" sx={{ fontWeight: 600 }}>
            {metric.label}
          </Typography>
          <Typography variant="h4" sx={{ mt: 0.75, color: metric.color, fontWeight: 700 }}>
            {metric.value}
          </Typography>
        </Box>
        <Box sx={{ bgcolor: metric.tint, color: metric.color, borderRadius: 2, p: 1.25, height: 48 }}>
          <Icon />
        </Box>
      </Stack>
      <Typography color="text.secondary" variant="caption" sx={{ mt: 1, display: 'block' }}>
        {metric.helper}
      </Typography>
    </Paper>
  )
}

function FilterChip({ label, active, onClick }) {
  return (
    <Chip
      label={label}
      onClick={onClick}
      size="small"
      sx={{
        fontWeight: 600,
        bgcolor: active ? t.brand : '#FFFFFF',
        color: active ? '#FFFFFF' : t.text.secondary,
        border: active ? `1px solid ${t.brand}` : `1px solid ${t.border.default}`,
        '&:hover': { bgcolor: active ? t.brand : t.surface.subtle },
      }}
    />
  )
}
