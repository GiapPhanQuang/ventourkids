import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { env } from '../../../core/config/env'
import { getStateMeta } from '../utils/trackerState'

const DEFAULT_CENTER = { lat: 10.762622, lng: 106.660172 }
const MAP4D_SDK_ID = 'map4d-web-sdk'
const MAP4D_CALLBACK = '__ventourKidsMap4dLoaded'
let map4dSdkPromise

function loadMap4dSdk() {
  if (window.map4d) return Promise.resolve(window.map4d)
  if (!env.map4dWebApiKey) return Promise.reject(new Error('Chua cau hinh Map4D Web API key.'))
  if (map4dSdkPromise) return map4dSdkPromise

  map4dSdkPromise = new Promise((resolve, reject) => {
    const timeout = window.setTimeout(() => reject(new Error('Map4D Web SDK khoi tao qua thoi gian cho.')), 15_000)
    window[MAP4D_CALLBACK] = () => {
      window.clearTimeout(timeout)
      window.map4d ? resolve(window.map4d) : reject(new Error('Map4D Web SDK khong khoi tao duoc.'))
    }

    const existingScript = document.getElementById(MAP4D_SDK_ID)
    if (existingScript) return

    const script = document.createElement('script')
    script.id = MAP4D_SDK_ID
    script.async = true
    script.src = `https://api.map4d.vn/sdk/map/js?version=2.0.0&key=${encodeURIComponent(env.map4dWebApiKey)}&callback=${MAP4D_CALLBACK}`
    script.onerror = () => {
      window.clearTimeout(timeout)
      reject(new Error('Khong the tai ban do Map4D.'))
    }
    document.head.appendChild(script)
  }).catch((error) => {
    map4dSdkPromise = undefined
    throw error
  })

  return map4dSdkPromise
}

function coordinateOf(location) {
  const lat = Number(location?.latitude ?? location?.lat)
  const lng = Number(location?.longitude ?? location?.lng)
  if (!Number.isFinite(lat) || !Number.isFinite(lng)) return null
  return { lat, lng }
}

function formatTime(ts) {
  if (!ts) return '-'
  try {
    return new Intl.DateTimeFormat('vi-VN', {
      hour: '2-digit',
      minute: '2-digit',
      second: '2-digit',
    }).format(new Date(ts))
  } catch {
    return ts
  }
}

function markerTitle(location) {
  const { label } = getStateMeta(location.trackerState ?? location.state)
  const battery = location.batteryLevel != null ? `${location.batteryLevel}%` : '-'
  const recorded = formatTime(location.recordedAt ?? location.lastKnownAt)
  return `${label} | Pin: ${battery} | Ghi nhan: ${recorded}`
}

export default function Map4dMapPanel({ locations = [], selectedId, onSelectLocation, style }) {
  const containerRef = useRef(null)
  const mapRef = useRef(null)
  const map4dRef = useRef(null)
  const markersRef = useRef([])
  const [mapInitError, setMapInitError] = useState(null)

  const validLocations = useMemo(
    () => locations.filter((location) => coordinateOf(location) !== null),
    [locations],
  )

  useEffect(() => {
    if (!containerRef.current || mapRef.current) return undefined

    let disposed = false
    const firstCoord = coordinateOf(validLocations[0]) ?? DEFAULT_CENTER

    loadMap4dSdk()
      .then((map4d) => {
        if (disposed || !containerRef.current) return
        map4dRef.current = map4d
        mapRef.current = new map4d.Map(containerRef.current, {
          center: firstCoord,
          zoom: 13,
          controls: true,
        })
        window.setTimeout(() => mapRef.current?.resize?.(), 0)
        setMapInitError(null)
      })
      .catch((error) => {
        if (disposed) return
        console.error('Failed to initialize Map4D:', error)
        setMapInitError(error?.message || 'Khong the khoi tao ban do Map4D.')
      })

    return () => {
      disposed = true
      markersRef.current.forEach((marker) => marker.setMap?.(null))
      markersRef.current = []
      mapRef.current?.destroy?.()
      mapRef.current = null
    }
  }, []) // init once on mount

  useEffect(() => {
    const map = mapRef.current
    const map4d = map4dRef.current
    if (!map || !map4d) return

    markersRef.current.forEach((marker) => marker.setMap?.(null))
    markersRef.current = []

    validLocations.forEach((location, index) => {
      const coord = coordinateOf(location)
      if (!coord) return

      const marker = new map4d.Marker({
        map,
        position: coord,
        title: markerTitle(location),
        label: String(index + 1),
        zIndex: 10,
      })
      marker.setMap?.(map)

      if (onSelectLocation && marker.addListener) {
        marker.addListener('click', () => onSelectLocation(location))
      }

      markersRef.current.push(marker)
    })
  }, [validLocations, onSelectLocation])

  useEffect(() => {
    const map = mapRef.current
    if (!map || !selectedId) return
    const loc = validLocations.find(
      (location) => location.assignmentId === selectedId || location.deviceId === selectedId,
    )
    const coord = loc ? coordinateOf(loc) : null
    if (!coord) return
    map.setCenter?.(coord)
    map.setZoom?.(15)
  }, [selectedId, validLocations])

  const handleRecenter = useCallback(() => {
    const map = mapRef.current
    if (!map || validLocations.length === 0) return
    const coord = coordinateOf(validLocations[0])
    if (!coord) return
    map.setCenter?.(coord)
    map.setZoom?.(13)
  }, [validLocations])

  if (!env.map4dWebApiKey) {
    return (
      <div style={{
        display: 'flex',
        alignItems: 'center',
        justifyContent: 'center',
        height: 420,
        background: '#f3f4f6',
        borderRadius: 12,
        border: '1px dashed #d1d5db',
        color: '#6b7280',
        fontSize: 14,
      }}>
        Chua cau hinh Map4D Web API key (VITE_MAP4D_WEB_API_KEY)
      </div>
    )
  }

  if (mapInitError) {
    return (
      <div style={{
        display: 'flex',
        flexDirection: 'column',
        alignItems: 'center',
        justifyContent: 'center',
        height: '100%',
        minHeight: 340,
        background: '#f9fafb',
        borderRadius: 12,
        border: '1px dashed #ef4444',
        color: '#ef4444',
        fontSize: 14,
        padding: 20,
        textAlign: 'center',
        gap: 8,
        ...style,
      }}>
        <strong style={{ fontSize: 16 }}>Loi tai ban do</strong>
        <span style={{ color: '#6b7280' }}>
          Khong the khoi tao ban do Map4D. Chi tiet loi: {mapInitError}
        </span>
        <span style={{ fontSize: 12, color: '#9ca3af' }}>
          Cac du lieu theo doi khac van hien thi binh thuong.
        </span>
      </div>
    )
  }

  return (
    <div style={{ position: 'relative', ...style }}>
      <div ref={containerRef} style={{ width: '100%', height: '100%', borderRadius: 12 }} />
      {validLocations.length > 0 && (
        <button
          type="button"
          onClick={handleRecenter}
          title="Ve trung tam"
          style={{
            position: 'absolute',
            bottom: 40,
            right: 12,
            background: '#fff',
            border: '1px solid #e5e7eb',
            borderRadius: 8,
            padding: '6px 10px',
            cursor: 'pointer',
            fontSize: 18,
            boxShadow: '0 2px 6px rgba(0,0,0,.15)',
            zIndex: 10,
          }}
        >
          @
        </button>
      )}
    </div>
  )
}
