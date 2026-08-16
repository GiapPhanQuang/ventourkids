import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { Box, IconButton, Tooltip, Typography } from '@mui/material'
import MyLocationOutlinedIcon from '@mui/icons-material/MyLocationOutlined'

import { env } from '../../../core/config/env'
import { getStateMeta } from '../utils/trackerState'

const DEFAULT_CENTER = { lat: 21.028511, lng: 105.804817 }
const MAP4D_SDK_ID = 'map4d-web-sdk'
const MAP4D_CALLBACK = '__ventourKidsMap4dLoaded'
const OVERLAY_DRAW_DELAY_MS = 250
const SELECTION_FOCUS_DELAY_MS = OVERLAY_DRAW_DELAY_MS + 50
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
    if (document.getElementById(MAP4D_SDK_ID)) return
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

function coordinateOf(value) {
  let lat = Number(value?.latitude ?? value?.lat)
  let lng = Number(value?.longitude ?? value?.lng)
  // Repair legacy checkpoint rows where longitude/latitude were persisted in
  // reverse order. A latitude outside ±90 is never valid.
  if (Number.isFinite(lat) && Number.isFinite(lng) && Math.abs(lat) > 90 && Math.abs(lng) <= 90) {
    ;[lat, lng] = [lng, lat]
  }
  return Number.isFinite(lat) && Number.isFinite(lng) && Math.abs(lat) <= 90 && Math.abs(lng) <= 180
    ? { lat, lng }
    : null
}

function centerOf(values) {
  if (!values.length) return DEFAULT_CENTER
  return values.reduce((center, coordinate) => ({
    lat: center.lat + coordinate.lat / values.length,
    lng: center.lng + coordinate.lng / values.length,
  }), { lat: 0, lng: 0 })
}

function focusCamera(map, coordinate, zoom = 15) {
  if (!map || !coordinate) return
  // Map4D's direct setCenter is not applied reliably after overlay redraws.
  // Its camera API keeps the selected GPS coordinate as the viewport target.
  if (typeof map.moveCamera === 'function') {
    map.moveCamera({ target: coordinate, zoom }, { animate: true, duration: 450 })
    return
  }
  if (typeof map.panTo === 'function') {
    map.panTo(coordinate, { animate: true, duration: 450 })
    map.setZoom?.(zoom)
    return
  }
  map.setCenter?.(coordinate)
  map.setZoom?.(zoom)
}

function timeLabel(value) {
  if (!value) return '-'
  return new Intl.DateTimeFormat('vi-VN', { hour: '2-digit', minute: '2-digit', second: '2-digit' })
    .format(new Date(value))
}

function checkpointMarkerColor(checkpoint) {
  const status = String(checkpoint?.progressStatus || '').toUpperCase()
  if (status === 'COMPLETED') return '#2e7d32'
  if (status === 'ARRIVED') return '#ed6c02'
  if (status === 'CURRENT') return '#0288d1'
  return '#64748b'
}

function checkpointCoordinateKey(checkpoint) {
  const coordinate = coordinateOf(checkpoint)
  if (!coordinate) return null
  // A visit and lunch at the same destination share its stored coordinate.
  return `${coordinate.lat.toFixed(6)},${coordinate.lng.toFixed(6)}`
}

export default function Map4dMapPanel({ locations = [], checkpoints = [], trail = [], selectedId, onSelectLocation, style }) {
  const nodeRef = useRef(null)
  const mapRef = useRef(null)
  const map4dRef = useRef(null)
  const overlaysRef = useRef([])
  const overlayTimerRef = useRef(null)
  const onSelectLocationRef = useRef(onSelectLocation)
  const initialFitDoneRef = useRef(false)
  const [mapReady, setMapReady] = useState(false)
  const [mapError, setMapError] = useState('')

  const validLocations = useMemo(
    () => locations.filter((location) => coordinateOf(location)),
    [locations],
  )
  const validCheckpoints = useMemo(
    () => checkpoints.filter((checkpoint) => coordinateOf(checkpoint)),
    [checkpoints],
  )
  const validTrail = useMemo(() => trail.filter((point) => coordinateOf(point)), [trail])
  const checkpointMarkers = useMemo(() => {
    const groups = new Map()
    validCheckpoints.forEach((checkpoint) => {
      const key = checkpointCoordinateKey(checkpoint)
      if (!key) return
      const group = groups.get(key) || { coordinate: coordinateOf(checkpoint), checkpoints: [] }
      group.checkpoints.push(checkpoint)
      groups.set(key, group)
    })
    let destinationNumber = 0
    return [...groups.values()].map((group) => {
      const kinds = new Set(group.checkpoints.map((checkpoint) => String(checkpoint.kind || '').toUpperCase()))
      if (kinds.has('PICKUP')) {
        return { ...group, label: 'XP', title: 'Điểm xuất phát', color: '#2e7d32' }
      }
      if (kinds.has('DROPOFF')) {
        return { ...group, label: 'KT', title: 'Điểm kết thúc', color: '#64748b' }
      }
      destinationNumber += 1
      const checkpoint = group.checkpoints[group.checkpoints.length - 1]
      return {
        ...group,
        label: `Đ${destinationNumber}`,
        title: `Điểm đến ${destinationNumber}`,
        color: checkpointMarkerColor(checkpoint),
      }
    })
  }, [validCheckpoints])
  const allCoordinates = useMemo(
    () => [...validLocations, ...validCheckpoints, ...validTrail].map(coordinateOf),
    [validCheckpoints, validLocations, validTrail],
  )

  useEffect(() => {
    onSelectLocationRef.current = onSelectLocation
  }, [onSelectLocation])

  useEffect(() => {
    if (!nodeRef.current || mapRef.current) return undefined
    let disposed = false
    loadMap4dSdk()
      .then((map4d) => {
        if (disposed || !nodeRef.current) return
        map4dRef.current = map4d
        mapRef.current = new map4d.Map(nodeRef.current, {
          center: DEFAULT_CENTER,
          zoom: 14,
          controls: true,
        })
        window.setTimeout(() => mapRef.current?.resize?.(), 0)
        setMapReady(true)
        setMapError('')
      })
      .catch((error) => !disposed && setMapError(error?.message || 'Không thể khởi tạo bản đồ Map4D.'))

    return () => {
      disposed = true
      window.clearTimeout(overlayTimerRef.current)
      overlaysRef.current.forEach((overlay) => overlay.setMap?.(null))
      overlaysRef.current = []
      mapRef.current?.destroy?.()
      mapRef.current = null
    }
  }, [])

  useEffect(() => {
    if (!mapReady || initialFitDoneRef.current || !allCoordinates.length) return
    focusCamera(mapRef.current, centerOf(allCoordinates), allCoordinates.length > 1 ? 12 : 14)
    initialFitDoneRef.current = true
  }, [allCoordinates, mapReady])

  useEffect(() => {
    if (!mapReady || !mapRef.current || !map4dRef.current) return
    window.clearTimeout(overlayTimerRef.current)
    overlaysRef.current.forEach((overlay) => overlay.setMap?.(null))
    overlaysRef.current = []
    // Map4D can silently drop overlays that are added before its container has
    // finished laying out.  Draw after the map's resize tick instead.
    overlayTimerRef.current = window.setTimeout(() => {
      const map4d = map4dRef.current
      const map = mapRef.current
      if (!map4d || !map) return
      map.resize?.()

      checkpointMarkers.forEach((group, index) => {
        const checkpoint = group.checkpoints[group.checkpoints.length - 1]
        const stepNames = group.checkpoints.map((item) => item.name).filter(Boolean).join(' · ')
        // Map4D Web SDK v2 expects the custom marker view as HTML text. Passing
        // an HTMLElement makes the SDK stringify it to "[object HTMLDivElement]".
        const iconView = `<div style="display: flex; flex-direction: column; align-items: center; color: ${group.color}; filter: drop-shadow(0px 2px 3px rgba(0,0,0,0.4));"><svg xmlns="http://www.w3.org/2000/svg" width="32" height="32" viewBox="0 0 24 24" fill="currentColor" stroke="white" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round"><path d="M21 10c0 7-9 13-9 13s-9-6-9-13a9 9 0 0 1 18 0z"></path><circle cx="12" cy="10" r="3" fill="white"></circle></svg><span style="font-size: 12px; font-weight: 800; text-shadow: -1px -1px 0 #fff, 1px -1px 0 #fff, -1px 1px 0 #fff, 1px 1px 0 #fff; margin-top: -4px;">${group.label}</span></div>`
        const marker = new map4d.Marker({
          map,
          position: group.coordinate,
          title: `${group.title}: ${stepNames || checkpoint.name || '-'}`,
          iconView,
          zIndex: 5 + index,
        })
        marker.setMap?.(map)
        overlaysRef.current.push(marker)
      })

      validLocations.forEach((location, index) => {
        const state = getStateMeta(location.signalStatus)
        const isStudent = location.targetType === 'SELECTED_STUDENT'
        const labelText = isStudent ? 'H' : `X${index + 1}`
        const selected = location.assignmentId === selectedId
        const color = state.color || '#1976d2'
        
        const iconSvg = isStudent 
          ? `<svg xmlns="http://www.w3.org/2000/svg" width="32" height="32" viewBox="0 0 24 24" fill="${color}" stroke="white" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="7" r="4"/><path d="M5.5 21v-2a4 4 0 0 1 4-4h5a4 4 0 0 1 4 4v2"/></svg>`
          : `<svg xmlns="http://www.w3.org/2000/svg" width="32" height="32" viewBox="0 0 24 24" fill="${color}" stroke="white" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round"><path d="M19 17h2c.6 0 1-.4 1-1v-3c0-.9-.7-1.7-1.5-1.9C18.7 10.6 16 10 16 10s-1.3-1.4-2.2-2.3c-.5-.4-1.1-.7-1.8-.7H5c-.6 0-1.1.4-1.4.9l-1.4 2.9A3.7 3.7 0 0 0 2 12v4c0 .6.4 1 1 1h2"/><circle cx="7" cy="17" r="2" fill="white"/><path d="M9 17h6"/><circle cx="17" cy="17" r="2" fill="white"/></svg>`
          
        const iconView = `<div style="display: flex; flex-direction: column; align-items: center; filter: drop-shadow(0px 2px 3px rgba(0,0,0,0.4)); cursor: pointer; transform: scale(${selected ? 1.25 : 1}); transition: transform 0.2s;">${iconSvg}<span style="font-size: 13px; font-weight: 800; color: ${color}; text-shadow: -1.5px -1.5px 0 #fff, 1.5px -1.5px 0 #fff, -1.5px 1.5px 0 #fff, 1.5px 1.5px 0 #fff; margin-top: -2px;">${labelText}</span></div>`
        
        const marker = new map4d.Marker({
          map,
          position: coordinateOf(location),
          title: `${state.label} | Pin ${location.batteryLevel ?? '-'}% | ${timeLabel(location.recordedAt)}`,
          iconView,
          zIndex: (selected ? 200 : 100) + index,
        })
        marker.setMap?.(map)
        marker.addListener?.('click', () => onSelectLocationRef.current?.(location))
        overlaysRef.current.push(marker)
      })
      if (validTrail.length > 1) {
        const polyline = new map4d.Polyline({ map, path: validTrail.map(coordinateOf), strokeColor: '#7c3aed', strokeWidth: 5, strokeOpacity: 0.85 })
        polyline.setMap?.(map)
        overlaysRef.current.push(polyline)
        const last = validTrail[validTrail.length - 1]
        const marker = new map4d.Marker({ map, position: coordinateOf(last), title: `Vị trí thiết bị ghi nhận gần nhất: ${timeLabel(last.recordedAt)}`, zIndex: 200 })
        marker.setMap?.(map)
        overlaysRef.current.push(marker)
      }
    }, OVERLAY_DRAW_DELAY_MS)

    return () => {
      window.clearTimeout(overlayTimerRef.current)
    }
  }, [checkpointMarkers, mapReady, selectedId, validLocations, validTrail])

  useEffect(() => {
    if (!mapReady || !selectedId) return
    const selected = validLocations.find((location) => location.assignmentId === selectedId)
    const coordinate = coordinateOf(selected)
    if (!coordinate) return
    // Marker redraw calls map.resize() after its delay. Focus afterwards,
    // otherwise that resize can restore the previous viewport and make a list
    // selection look as though it did nothing.
    const timer = window.setTimeout(() => {
      mapRef.current?.resize?.()
      focusCamera(mapRef.current, coordinate)
    }, SELECTION_FOCUS_DELAY_MS)
    return () => window.clearTimeout(timer)
  }, [mapReady, selectedId, validLocations])

  const recenter = useCallback(() => {
    if (!mapRef.current || !allCoordinates.length) return
    focusCamera(mapRef.current, centerOf(allCoordinates), allCoordinates.length > 1 ? 12 : 14)
  }, [allCoordinates])

  if (!env.map4dWebApiKey || mapError) {
    return (
      <Box sx={{ ...style, minHeight: 420, display: 'grid', placeItems: 'center', bgcolor: 'grey.50', p: 3, textAlign: 'center' }}>
        <Box>
          <Typography sx={{ fontWeight: 750 }}>{mapError ? 'Không thể tải Map4D' : 'Chưa cấu hình Map4D Web API key'}</Typography>
          <Typography variant="body2" color="text.secondary" sx={{ mt: 0.5 }}>
            {mapError || 'Thiết lập VITE_MAP4D_WEB_API_KEY để hiển thị bản đồ.'}
          </Typography>
        </Box>
      </Box>
    )
  }

  return (
    <Box sx={{ position: 'relative', ...style }}>
      <Box ref={nodeRef} sx={{ width: '100%', height: '100%', minHeight: 'inherit' }} />
      {allCoordinates.length > 0 && (
        <Tooltip title="Hiển thị toàn bộ điểm">
          <IconButton
            onClick={recenter}
            aria-label="Hiển thị toàn bộ điểm"
            sx={{ position: 'absolute', right: 12, bottom: 36, bgcolor: 'background.paper', border: '1px solid', borderColor: 'divider', boxShadow: 2, '&:hover': { bgcolor: 'background.paper' } }}
          >
            <MyLocationOutlinedIcon />
          </IconButton>
        </Tooltip>
      )}
    </Box>
  )
}
