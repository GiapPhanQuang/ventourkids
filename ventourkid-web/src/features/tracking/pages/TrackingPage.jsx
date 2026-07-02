import { useState, useCallback } from 'react'
import {
  Alert,
  Box,
  Card,
  CardContent,
  Chip,
  Divider,
  IconButton,
  InputAdornment,
  List,
  ListItemButton,
  ListItemIcon,
  ListItemText,
  Skeleton,
  Stack,
  TextField,
  Tooltip,
  Typography,
} from '@mui/material'
import BatteryAlertIcon from '@mui/icons-material/BatteryAlert'
import BatteryChargingFullIcon from '@mui/icons-material/BatteryChargingFull'
import DirectionsBusIcon from '@mui/icons-material/DirectionsBus'
import GpsFixedIcon from '@mui/icons-material/GpsFixed'
import MyLocationIcon from '@mui/icons-material/MyLocation'
import RefreshIcon from '@mui/icons-material/Refresh'
import SearchIcon from '@mui/icons-material/Search'
import SignalWifiOffIcon from '@mui/icons-material/SignalWifiOff'

import AppPageHeader from '../../../shared/components/AppPageHeader'
import TrackAsiaMapPanel from '../components/TrackAsiaMapPanel'
import { useTracking } from '../hooks/useTracking'
import { getStateMeta } from '../utils/trackerState'

// ─── Helpers ─────────────────────────────────────────────────────────────────

function formatTime(ts) {
  if (!ts) return '—'
  try {
    return new Intl.DateTimeFormat('vi-VN', {
      day: '2-digit', month: '2-digit',
      hour: '2-digit', minute: '2-digit', second: '2-digit',
    }).format(new Date(ts))
  } catch {
    return ts
  }
}

function BatteryIcon({ level }) {
  if (level == null) return null
  if (level < 20) return <BatteryAlertIcon sx={{ fontSize: 16, color: 'error.main' }} />
  return <BatteryChargingFullIcon sx={{ fontSize: 16, color: 'success.main' }} />
}

function StateChip({ state }) {
  const { label, color, bg } = getStateMeta(state)
  return (
    <Box
      component="span"
      sx={{
        px: 1.2, py: 0.3,
        borderRadius: '999px',
        fontSize: 11, fontWeight: 700,
        color, background: bg,
        display: 'inline-block',
        lineHeight: 1.6,
      }}
    >
      {label}
    </Box>
  )
}

// ─── Sidebar list item ────────────────────────────────────────────────────────

function TrackerListItem({ location, selected, onSelect }) {
  const { color } = getStateMeta(location.trackerState)
  const hasLowBat = location.batteryLevel != null && location.batteryLevel < 20

  return (
    <ListItemButton
      selected={selected}
      onClick={() => onSelect(location)}
      sx={{
        borderRadius: 2,
        mb: 0.5,
        border: '1px solid',
        borderColor: selected ? 'primary.main' : 'divider',
        '&.Mui-selected': { bgcolor: 'primary.50' },
      }}
    >
      <ListItemIcon sx={{ minWidth: 36 }}>
        <Box
          sx={{
            width: 12, height: 12, borderRadius: '50%',
            bgcolor: color,
            boxShadow: `0 0 6px ${color}88`,
          }}
        />
      </ListItemIcon>
      <ListItemText
        primary={
          <Box sx={{ display: 'flex', alignItems: 'center', gap: 0.8 }}>
            <Typography variant="body2" fontWeight={600} noWrap>
              {location.assignmentId?.slice(0, 8) ?? '—'}
            </Typography>
            {hasLowBat && <BatteryAlertIcon sx={{ fontSize: 14, color: 'error.main' }} />}
          </Box>
        }
        secondary={
          <Typography variant="caption" color="text.disabled" noWrap>
            {formatTime(location.recordedAt)}
          </Typography>
        }
      />
      <StateChip state={location.trackerState} />
    </ListItemButton>
  )
}

// ─── Detail card ─────────────────────────────────────────────────────────────

function TrackerDetailCard({ location }) {
  if (!location) return null
  const { batteryLevel, trackerState, latitude, longitude, recordedAt, sourceType } = location

  const rows = [
    { label: 'Trạng thái', value: <StateChip state={trackerState} /> },
    { label: 'Kinh độ', value: longitude != null ? Number(longitude).toFixed(6) : '—' },
    { label: 'Vĩ độ', value: latitude != null ? Number(latitude).toFixed(6) : '—' },
    {
      label: 'Pin',
      value: batteryLevel != null
        ? <Box sx={{ display: 'flex', alignItems: 'center', gap: 0.5 }}>
            <BatteryIcon level={batteryLevel} />
            <span>{batteryLevel}%</span>
          </Box>
        : '—',
    },
    { label: 'Nguồn', value: sourceType ?? '—' },
    { label: 'Ghi nhận lúc', value: formatTime(recordedAt) },
  ]

  return (
    <Card variant="outlined" sx={{ borderRadius: 2 }}>
      <CardContent sx={{ pb: '12px !important' }}>
        <Typography variant="subtitle2" color="text.secondary" gutterBottom>
          Chi tiết thiết bị
        </Typography>
        <Stack divider={<Divider />} spacing={0}>
          {rows.map(({ label, value }) => (
            <Box key={label} sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', py: 1 }}>
              <Typography variant="caption" color="text.disabled">{label}</Typography>
              <Typography variant="body2" fontWeight={500}>{value}</Typography>
            </Box>
          ))}
        </Stack>
      </CardContent>
    </Card>
  )
}

// ─── Stats bar ────────────────────────────────────────────────────────────────

function StatsBar({ locations }) {
  const total = locations.length
  const active = locations.filter((l) => l.trackerState === 'ACTIVE').length
  const offline = locations.filter((l) => ['OFFLINE', 'STALE'].includes(l.trackerState)).length
  const lowBat = locations.filter((l) => l.batteryLevel != null && l.batteryLevel < 20).length

  const stats = [
    { icon: <DirectionsBusIcon />, label: 'Thiết bị', value: total, color: 'primary.main' },
    { icon: <GpsFixedIcon />, label: 'Đang hoạt động', value: active, color: 'success.main' },
    { icon: <SignalWifiOffIcon />, label: 'Mất kết nối', value: offline, color: 'error.main' },
    { icon: <BatteryAlertIcon />, label: 'Pin thấp', value: lowBat, color: 'warning.main' },
  ]

  return (
    <Box sx={{ display: 'grid', gridTemplateColumns: 'repeat(4, 1fr)', gap: 1.5, mb: 2 }}>
      {stats.map(({ icon, label, value, color }) => (
        <Card key={label} variant="outlined" sx={{ borderRadius: 2 }}>
          <CardContent sx={{ p: '12px 16px !important' }}>
            <Box sx={{ display: 'flex', alignItems: 'center', gap: 1, mb: 0.5 }}>
              <Box sx={{ color, display: 'flex', '& .MuiSvgIcon-root': { fontSize: 18 } }}>
                {icon}
              </Box>
              <Typography variant="caption" color="text.secondary">{label}</Typography>
            </Box>
            <Typography variant="h5" fontWeight={700}>{value}</Typography>
          </CardContent>
        </Card>
      ))}
    </Box>
  )
}

// ─── Main Page ────────────────────────────────────────────────────────────────

export default function TrackingPage() {
  const [operationPlanId, setOperationPlanId] = useState('')
  const [activeOperationPlanId, setActiveOperationPlanId] = useState('')
  const [selectedLocation, setSelectedLocation] = useState(null)
  const [search, setSearch] = useState('')

  const { locations, loading, error, refresh } = useTracking(activeOperationPlanId)

  const handleSearch = useCallback((event) => {
    event.preventDefault()
    const val = operationPlanId.trim()
    if (!val) return
    setActiveOperationPlanId(val)
    setSelectedLocation(null)
  }, [operationPlanId])

  const filtered = locations.filter((l) => {
    if (!search) return true
    const q = search.toLowerCase()
    return (
      l.assignmentId?.toLowerCase().includes(q) ||
      l.trackerState?.toLowerCase().includes(q)
    )
  })

  return (
    <Box sx={{ display: 'flex', flexDirection: 'column', height: '100%' }}>
      {/* Header */}
      <AppPageHeader
        title="Theo dõi vị trí"
        description="Giám sát vị trí xe và thiết bị theo thời gian thực."
        action={
          activeOperationPlanId && (
            <Tooltip title="Làm mới dữ liệu">
              <IconButton onClick={refresh} size="small" color="primary">
                <RefreshIcon />
              </IconButton>
            </Tooltip>
          )
        }
      />

      {/* Operation plan search bar */}
      <Box
        component="form"
        onSubmit={handleSearch}
        sx={{ display: 'flex', gap: 1.5, mb: 2.5 }}
      >
        <TextField
          id="tracking-operation-plan-input"
          size="small"
          fullWidth
          label="Mã kế hoạch vận hành (Operation Plan ID)"
          placeholder="Nhập UUID kế hoạch vận hành…"
          value={operationPlanId}
          onChange={(e) => setOperationPlanId(e.target.value)}
          InputProps={{
            startAdornment: (
              <InputAdornment position="start">
                <MyLocationIcon fontSize="small" color="action" />
              </InputAdornment>
            ),
          }}
        />
        <Box
          component="button"
          type="submit"
          sx={{
            px: 3, borderRadius: 2, border: 'none',
            bgcolor: 'primary.main', color: '#fff',
            fontWeight: 600, fontSize: 14, cursor: 'pointer',
            whiteSpace: 'nowrap',
            '&:hover': { bgcolor: 'primary.dark' },
            transition: 'background .2s',
          }}
        >
          Theo dõi
        </Box>
      </Box>

      {/* Error */}
      {error && (
        <Alert severity="error" sx={{ mb: 2 }} onClose={() => {}}>
          {error}
        </Alert>
      )}

      {/* Stats */}
      {locations.length > 0 && <StatsBar locations={locations} />}

      {/* Main grid: sidebar + map */}
      {activeOperationPlanId ? (
        <Box
          sx={{
            display: 'grid',
            gridTemplateColumns: { xs: '1fr', md: '280px 1fr' },
            gap: 2,
            flex: 1,
            minHeight: 0,
          }}
        >
          {/* Sidebar */}
          <Box sx={{ display: 'flex', flexDirection: 'column', gap: 1.5, overflow: 'auto' }}>
            {/* Filter */}
            <TextField
              id="tracking-search-filter"
              size="small"
              fullWidth
              placeholder="Lọc thiết bị…"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              InputProps={{
                startAdornment: (
                  <InputAdornment position="start">
                    <SearchIcon fontSize="small" color="action" />
                  </InputAdornment>
                ),
              }}
            />

            {/* Tracker list */}
            <Box sx={{ flex: 1, overflow: 'auto' }}>
              {loading ? (
                Array.from({ length: 4 }).map((_, i) => (
                  <Skeleton key={i} variant="rounded" height={56} sx={{ mb: 0.5, borderRadius: 2 }} />
                ))
              ) : filtered.length === 0 ? (
                <Box sx={{
                  border: '1px dashed', borderColor: 'divider', borderRadius: 2,
                  p: 3, textAlign: 'center', color: 'text.disabled',
                }}>
                  <GpsFixedIcon sx={{ fontSize: 32, mb: 1, opacity: 0.4 }} />
                  <Typography variant="body2">
                    {locations.length === 0
                      ? 'Không có thiết bị nào trong kế hoạch này'
                      : 'Không tìm thấy thiết bị phù hợp'}
                  </Typography>
                </Box>
              ) : (
                <List dense disablePadding>
                  {filtered.map((loc) => (
                    <TrackerListItem
                      key={loc.assignmentId ?? loc.deviceId}
                      location={loc}
                      selected={
                        selectedLocation?.assignmentId === loc.assignmentId ||
                        selectedLocation?.deviceId === loc.deviceId
                      }
                      onSelect={setSelectedLocation}
                    />
                  ))}
                </List>
              )}
            </Box>

            {/* Detail card */}
            {selectedLocation && (
              <TrackerDetailCard location={selectedLocation} />
            )}
          </Box>

          {/* Map */}
          <Box sx={{ minHeight: { xs: 340, md: 0 }, borderRadius: 2, overflow: 'hidden', border: '1px solid', borderColor: 'divider' }}>
            <TrackAsiaMapPanel
              locations={filtered}
              selectedId={selectedLocation?.assignmentId ?? selectedLocation?.deviceId}
              onSelectLocation={setSelectedLocation}
              style={{ width: '100%', height: '100%', minHeight: 340 }}
            />
          </Box>
        </Box>
      ) : (
        /* Empty state */
        <Box sx={{
          flex: 1,
          border: '1px dashed', borderColor: 'divider', borderRadius: 3,
          display: 'flex', flexDirection: 'column',
          alignItems: 'center', justifyContent: 'center',
          gap: 1.5, color: 'text.disabled', py: 8,
        }}>
          <MyLocationIcon sx={{ fontSize: 52, opacity: 0.3 }} />
          <Typography variant="h6" color="text.secondary">Chưa có kế hoạch vận hành</Typography>
          <Typography variant="body2" textAlign="center" maxWidth={380}>
            Nhập mã kế hoạch vận hành (Operation Plan ID) ở trên và nhấn{' '}
            <b>Theo dõi</b> để bắt đầu xem vị trí thiết bị GPS.
          </Typography>
        </Box>
      )}
    </Box>
  )
}
