import { useEffect, useMemo, useRef, useState } from 'react'
import {
  Alert,
  Box,
  CircularProgress,
  Dialog,
  DialogContent,
  DialogTitle,
  Divider,
  List,
  ListItem,
  ListItemText,
  Stack,
  Typography,
} from '@mui/material'
import LocationOnOutlinedIcon from '@mui/icons-material/LocationOnOutlined'
import RouteOutlinedIcon from '@mui/icons-material/RouteOutlined'

import { env } from '../../../../core/config/env'

const MAP4D_SDK_ID = 'map4d-web-sdk'
const MAP4D_CALLBACK = '__ventourKidsMap4dLoaded'
let map4dSdkPromise

function loadMap4dSdk() {
  if (window.map4d) return Promise.resolve(window.map4d)
  if (!env.map4dWebApiKey) return Promise.reject(new Error('Chưa cấu hình Map4D Web API key.'))
  if (map4dSdkPromise) return map4dSdkPromise

  map4dSdkPromise = new Promise((resolve, reject) => {
    const timeout = window.setTimeout(() => reject(new Error('Map4D Web SDK khởi tạo quá thời gian chờ.')), 15_000)
    window[MAP4D_CALLBACK] = () => {
      window.clearTimeout(timeout)
      window.map4d ? resolve(window.map4d) : reject(new Error('Map4D Web SDK không khởi tạo được.'))
    }
    const script = document.createElement('script')
    script.id = MAP4D_SDK_ID
    script.async = true
    script.src = `https://api.map4d.vn/sdk/map/js?version=2.0.0&key=${encodeURIComponent(env.map4dWebApiKey)}&callback=${MAP4D_CALLBACK}`
    script.onerror = () => {
      window.clearTimeout(timeout)
      reject(new Error('Không thể tải bản đồ Map4D.'))
    }
    document.head.appendChild(script)
  }).catch((error) => {
    map4dSdkPromise = undefined
    throw error
  })
  return map4dSdkPromise
}

function centerOf(stops) {
  return stops.reduce(
    (center, stop) => ({ lat: center.lat + stop.latitude / stops.length, lng: center.lng + stop.longitude / stops.length }),
    { lat: 0, lng: 0 },
  )
}

function TourRouteMapDialog({ open, tour, loading, error, onClose }) {
  const mapNode = useRef(null)
  const [mapError, setMapError] = useState('')

  const stops = useMemo(() => tour?.route?.stops || tour?.destinations || [], [tour])
  const route = tour?.route?.routes?.[0]

  useEffect(() => {
    if (!open || loading || !mapNode.current || stops.length === 0) return undefined
    let disposed = false
    let map
    let overlayTimer
    setMapError('')

    loadMap4dSdk()
      .then((map4d) => {
        if (disposed || !mapNode.current) return
        map = new map4d.Map(mapNode.current, { center: centerOf(stops), zoom: stops.length === 1 ? 14 : 11, controls: true })
        window.setTimeout(() => map?.resize?.(), 0)
        // Map4D can silently drop overlays created during the dialog's opening transition.
        overlayTimer = window.setTimeout(() => {
          if (disposed) return
          map?.resize?.()
          stops.forEach((stop, index) => {
            const marker = new map4d.Marker({
              map,
              position: { lat: stop.latitude, lng: stop.longitude },
              title: `${index + 1}. ${stop.name}`,
              label: String(index + 1),
              zIndex: 10 + index,
            })
            marker.setMap?.(map)
          })
          if (route?.path?.length > 1) {
            const polyline = new map4d.Polyline({
              map,
              path: route.path.map((point) => ({ lat: point.latitude, lng: point.longitude })),
              strokeColor: '#0f766e',
              strokeWidth: 6,
              strokeOpacity: 0.82,
            })
            polyline.setMap?.(map)
          }
        }, 300)
      })
      .catch((reason) => !disposed && setMapError(reason.message || 'Không thể hiển thị bản đồ Map4D.'))

    return () => {
      disposed = true
      window.clearTimeout(overlayTimer)
      map?.destroy?.()
    }
  }, [open, loading, route, stops])

  return (
    <Dialog open={open} onClose={onClose} fullWidth maxWidth="md">
      <DialogTitle sx={{ pb: 1 }}>
        <Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}>
          <RouteOutlinedIcon color="primary" />
          <Typography variant="h6" sx={{ fontWeight: 800 }}>{tour?.tourName || 'Lộ trình tour'}</Typography>
        </Stack>
      </DialogTitle>
      <DialogContent>
        {loading ? (
          <Stack sx={{ alignItems: 'center', py: 7 }} spacing={1.5}>
            <CircularProgress size={30} />
            <Typography color="text.secondary">Đang tạo tuyến đường dự kiến...</Typography>
          </Stack>
        ) : error ? (
          <Alert severity="warning">{error}</Alert>
        ) : stops.length === 0 ? (
          <Alert severity="info">Tour này chưa có điểm đến kèm tọa độ để hiển thị lộ trình.</Alert>
        ) : (
          <Stack spacing={2}>
            <Box ref={mapNode} sx={{ width: '100%', height: 390, position: 'relative', overflow: 'hidden', borderRadius: 2, bgcolor: 'grey.100' }} />
            {mapError && <Alert severity="warning">{mapError}</Alert>}
            {!mapError && !route?.path?.length && stops.length > 1 && (
              <Alert severity="info">Map4D chưa trả về đường đi chi tiết. Các điểm đến vẫn được hiển thị theo thứ tự lịch trình.</Alert>
            )}
            <Divider />
            <Typography variant="subtitle2" sx={{ fontWeight: 800 }}>Điểm đến theo lịch trình</Typography>
            <List dense disablePadding>
              {stops.map((stop, index) => (
                <ListItem key={`${stop.name}-${index}`} disableGutters>
                  <LocationOnOutlinedIcon color="primary" fontSize="small" sx={{ mr: 1 }} />
                  <ListItemText primary={`${index + 1}. ${stop.name}`} />
                </ListItem>
              ))}
            </List>
          </Stack>
        )}
      </DialogContent>
    </Dialog>
  )
}

export default TourRouteMapDialog
