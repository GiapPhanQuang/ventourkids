import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import trackasiagl from 'trackasia-gl'
import 'trackasia-gl/dist/trackasia-gl.css'
import { env } from '../../../core/config/env'
import { getStateMeta } from '../utils/trackerState'

const DEFAULT_CENTER = [106.660172, 10.762622] // Hồ Chí Minh

function coordinateOf(location) {
  const lat = Number(location?.latitude ?? location?.lat)
  const lng = Number(location?.longitude ?? location?.lng)
  if (!Number.isFinite(lat) || !Number.isFinite(lng)) return null
  return [lng, lat]
}

function makeMarkerEl(state) {
  const { color } = getStateMeta(state)
  const el = document.createElement('div')
  el.style.cssText = `
    width:32px;height:32px;border-radius:50%;
    background:${color};border:3px solid #fff;
    box-shadow:0 2px 8px rgba(0,0,0,.35);
    cursor:pointer;
    transition:transform .15s ease;
  `
  el.addEventListener('mouseenter', () => { el.style.transform = 'scale(1.15)' })
  el.addEventListener('mouseleave', () => { el.style.transform = 'scale(1)' })
  return el
}

function formatTime(ts) {
  if (!ts) return '—'
  try {
    return new Intl.DateTimeFormat('vi-VN', {
      hour: '2-digit', minute: '2-digit', second: '2-digit',
    }).format(new Date(ts))
  } catch {
    return ts
  }
}

function popupHtml(location) {
  const { label, color, bg } = getStateMeta(location.trackerState ?? location.state)
  const battery = location.batteryLevel != null ? `${location.batteryLevel}%` : '—'
  const recorded = formatTime(location.recordedAt ?? location.lastKnownAt)
  return `
    <div style="font-family:inherit;min-width:180px;padding:4px 0">
      <div style="
        display:inline-block;padding:2px 10px;border-radius:999px;
        background:${bg};color:${color};font-size:12px;font-weight:600;margin-bottom:8px;
      ">${label}</div>
      <div style="display:grid;gap:4px">
        <div style="font-size:12px;color:#6b7280">🔋 Pin: <b style="color:#111">${battery}</b></div>
        <div style="font-size:12px;color:#6b7280">📍 Ghi nhận: <b style="color:#111">${recorded}</b></div>
        <div style="font-size:11px;color:#9ca3af;margin-top:2px">
          ${Number(location.latitude ?? location.lat).toFixed(6)},
          ${Number(location.longitude ?? location.lng).toFixed(6)}
        </div>
      </div>
    </div>
  `
}

export default function TrackAsiaMapPanel({ locations = [], selectedId, onSelectLocation, style }) {
  const containerRef = useRef(null)
  const mapRef = useRef(null)
  const markersRef = useRef([])
  const [mapInitError, setMapInitError] = useState(null)

  const validLocations = useMemo(
    () => locations.filter((l) => coordinateOf(l) !== null),
    [locations],
  )

  // Init map once
  useEffect(() => {
    if (!env.trackAsiaStyleUrl || !containerRef.current || mapRef.current) return

    const firstCoord = coordinateOf(validLocations[0]) ?? DEFAULT_CENTER
    try {
      mapRef.current = new trackasiagl.Map({
        container: containerRef.current,
        style: env.trackAsiaStyleUrl,
        center: firstCoord,
        zoom: 13,
      })
      mapRef.current.addControl(new trackasiagl.NavigationControl(), 'top-right')
      mapRef.current.addControl(new trackasiagl.ScaleControl({ maxWidth: 100 }), 'bottom-left')
      setMapInitError(null)
    } catch (err) {
      console.error('Failed to initialize TrackAsia Map:', err)
      setMapInitError(err?.message || 'Failed to initialize WebGL context')
    }

    return () => {
      mapRef.current?.remove()
      mapRef.current = null
    }
  }, []) // intentionally only on mount

  // Sync markers whenever locations change
  useEffect(() => {
    const map = mapRef.current
    if (!map) return

    markersRef.current.forEach((m) => m.remove())
    markersRef.current = []

    validLocations.forEach((location) => {
      const coord = coordinateOf(location)
      if (!coord) return

      const el = makeMarkerEl(location.trackerState ?? location.state)
      if (onSelectLocation) {
        el.addEventListener('click', (e) => {
          e.stopPropagation()
          onSelectLocation(location)
        })
      }

      const popup = new trackasiagl.Popup({ offset: 20, closeButton: false })
        .setHTML(popupHtml(location))

      const marker = new trackasiagl.Marker({ element: el })
        .setLngLat(coord)
        .setPopup(popup)
        .addTo(map)

      markersRef.current.push(marker)
    })
  }, [validLocations, onSelectLocation])

  // Fly to selected
  useEffect(() => {
    const map = mapRef.current
    if (!map || !selectedId) return
    const loc = validLocations.find(
      (l) => l.assignmentId === selectedId || l.deviceId === selectedId,
    )
    const coord = loc ? coordinateOf(loc) : null
    if (coord) map.flyTo({ center: coord, zoom: 15 })
  }, [selectedId, validLocations])

  const handleRecenter = useCallback(() => {
    const map = mapRef.current
    if (!map || validLocations.length === 0) return
    const coord = coordinateOf(validLocations[0])
    if (coord) map.flyTo({ center: coord, zoom: 13 })
  }, [validLocations])

  if (!env.trackAsiaStyleUrl) {
    return (
      <div style={{
        display: 'flex', alignItems: 'center', justifyContent: 'center',
        height: 420, background: '#f3f4f6', borderRadius: 12,
        border: '1px dashed #d1d5db', color: '#6b7280', fontSize: 14,
      }}>
        Chưa cấu hình TrackAsia Style URL (VITE_TRACKASIA_STYLE_URL)
      </div>
    )
  }

  if (mapInitError) {
    return (
      <div style={{
        display: 'flex', flexDirection: 'column', alignItems: 'center', justifyContent: 'center',
        height: '100%', minHeight: 340, background: '#f9fafb', borderRadius: 12,
        border: '1px dashed #ef4444', color: '#ef4444', fontSize: 14, padding: 20,
        textAlign: 'center', gap: 8, ...style
      }}>
        <strong style={{ fontSize: 16 }}>⚠️ Lỗi tải bản đồ (Map Error)</strong>
        <span style={{ color: '#6b7280' }}>
          Môi trường trình duyệt của bạn không hỗ trợ khởi tạo bản đồ TrackAsia GL (WebGL). Chi tiết lỗi: {mapInitError}
        </span>
        <span style={{ fontSize: 12, color: '#9ca3af' }}>
          (Nếu đang chạy test headless, lỗi này là bình thường và các dữ liệu theo dõi khác vẫn hiển thị đúng)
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
          title="Về trung tâm"
          style={{
            position: 'absolute', bottom: 40, right: 12,
            background: '#fff', border: '1px solid #e5e7eb',
            borderRadius: 8, padding: '6px 10px', cursor: 'pointer',
            fontSize: 18, boxShadow: '0 2px 6px rgba(0,0,0,.15)',
            zIndex: 10,
          }}
        >🎯</button>
      )}
    </div>
  )
}

