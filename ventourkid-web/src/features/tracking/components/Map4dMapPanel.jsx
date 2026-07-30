import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { Box, IconButton, Tooltip, Typography } from '@mui/material'
import MyLocationOutlinedIcon from '@mui/icons-material/MyLocationOutlined'

import { env } from '../../../core/config/env'
import { getStateMeta } from '../utils/trackerState'

const DEFAULT_CENTER = { lat: 10.762622, lng: 106.660172 }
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
  const lat = Number(value?.latitude ?? value?.lat)
  const lng = Number(value?.longitude ?? value?.lng)
  return Number.isFinite(lat) && Number.isFinite(lng) ? { lat, lng } : null
}

function centerOf(values) {
  if (!values.length) return DEFAULT_CENTER
  return values.reduce((center, coordinate) => ({
    lat: center.lat + coordinate.lat / values.length,
    lng: center.lng + coordinate.lng / values.length,
  }), { lat: 0, lng: 0 })
}

function timeLabel(value) {
  if (!value) return '-'
  return new Intl.DateTimeFormat('vi-VN', { hour: '2-digit', minute: '2-digit', second: '2-digit' })
    .format(new Date(value))
}

function checkpointMarker(checkpoint, index) {
  switch (checkpoint?.kind) {
    case 'PICKUP':
      return { label: 'Đ', title: 'Điểm đón' }
    case 'DROPOFF':
      return { label: 'T', title: 'Điểm trả' }
    case 'MEAL':
      return { label: 'Ă', title: 'Điểm ăn' }
    default:
      return { label: String(index + 1), title: `Điểm đến ${index + 1}` }
  }
}

export default function Map4dMapPanel({ locations = [], checkpoints = [], selectedId, onSelectLocation, style }) {
  const nodeRef = useRef(null)
  const mapRef = useRef(null)
  const map4dRef = useRef(null)
  const overlaysRef = useRef([])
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
  const allCoordinates = useMemo(
    () => [...validLocations, ...validCheckpoints].map(coordinateOf),
    [validCheckpoints, validLocations],
  )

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
      overlaysRef.current.forEach((overlay) => overlay.setMap?.(null))
      overlaysRef.current = []
      mapRef.current?.destroy?.()
      mapRef.current = null
    }
  }, [])

  useEffect(() => {
    if (!mapReady || initialFitDoneRef.current || !allCoordinates.length) return
    mapRef.current?.setCenter?.(centerOf(allCoordinates))
    mapRef.current?.setZoom?.(allCoordinates.length > 1 ? 12 : 14)
    initialFitDoneRef.current = true
  }, [allCoordinates, mapReady])

  useEffect(() => {
    if (!mapReady || !mapRef.current || !map4dRef.current) return
    overlaysRef.current.forEach((overlay) => overlay.setMap?.(null))
    overlaysRef.current = []
    const map4d = map4dRef.current
    const map = mapRef.current

    validCheckpoints.forEach((checkpoint, index) => {
      const markerInfo = checkpointMarker(checkpoint, index)
      const marker = new map4d.Marker({
        map,
        position: coordinateOf(checkpoint),
        title: `${markerInfo.title}: ${checkpoint.name}`,
        label: markerInfo.label,
        zIndex: 5 + index,
      })
      marker.setMap?.(map)
      overlaysRef.current.push(marker)
    })

    validLocations.forEach((location, index) => {
      const state = getStateMeta(location.signalStatus)
      const marker = new map4d.Marker({
        map,
        position: coordinateOf(location),
        title: `${state.label} | Pin ${location.batteryLevel ?? '-'}% | ${timeLabel(location.recordedAt)}`,
        label: location.targetType === 'SELECTED_STUDENT' ? 'H' : `X${index + 1}`,
        zIndex: 100 + index,
      })
      marker.setMap?.(map)
      marker.addListener?.('click', () => onSelectLocation?.(location))
      overlaysRef.current.push(marker)
    })
  }, [mapReady, onSelectLocation, validCheckpoints, validLocations])

  useEffect(() => {
    if (!mapReady || !selectedId) return
    const selected = validLocations.find((location) => location.assignmentId === selectedId)
    const coordinate = coordinateOf(selected)
    if (!coordinate) return
    mapRef.current?.setCenter?.(coordinate)
    mapRef.current?.setZoom?.(15)
  }, [mapReady, selectedId, validLocations])

  const recenter = useCallback(() => {
    if (!mapRef.current || !allCoordinates.length) return
    mapRef.current.setCenter?.(centerOf(allCoordinates))
    mapRef.current.setZoom?.(allCoordinates.length > 1 ? 12 : 14)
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
