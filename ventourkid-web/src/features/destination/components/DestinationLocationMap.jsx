import { useCallback, useEffect, useRef, useState } from 'react'
import { Crosshair, LocateFixed, MapPin } from 'lucide-react'

import { env } from '../../../core/config/env'

const DEFAULT_CENTER = { lat: 21.028511, lng: 105.804817 }
const DEFAULT_ZOOM = 14
const MAP4D_SDK_ID = 'map4d-web-sdk'
const MAP4D_CALLBACK = '__ventourKidsMap4dLoaded'
let map4dSdkPromise

function loadMap4dSdk() {
  if (window.map4d) return Promise.resolve(window.map4d)
  if (!env.map4dWebApiKey) return Promise.reject(new Error('Chưa cấu hình Map4D Web API key.'))
  if (map4dSdkPromise) return map4dSdkPromise

  map4dSdkPromise = new Promise((resolve, reject) => {
    const timeout = window.setTimeout(
      () => reject(new Error('Map4D Web SDK khởi tạo quá thời gian chờ.')),
      15_000,
    )
    window[MAP4D_CALLBACK] = () => {
      window.clearTimeout(timeout)
      window.map4d
        ? resolve(window.map4d)
        : reject(new Error('Map4D Web SDK không khởi tạo được.'))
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

function toCoordinate(value) {
  if (value == null) return null
  const lat =
    typeof value.lat === 'function'
      ? value.lat()
      : Number(value.lat ?? value.latitude)
  const lng =
    typeof value.lng === 'function'
      ? value.lng()
      : Number(value.lng ?? value.longitude)
  return Number.isFinite(lat) && Number.isFinite(lng) ? { lat, lng } : null
}

/**
 * Interactive Map4D panel: click / drag marker to pick coords, or use GPS.
 * Controlled by latitude/longitude props from the destination form.
 */
function DestinationLocationMap({
  latitude,
  longitude,
  readOnly = false,
  onPickLocation,
  className = '',
}) {
  const nodeRef = useRef(null)
  const mapRef = useRef(null)
  const map4dRef = useRef(null)
  const markerRef = useRef(null)
  const clickListenerRef = useRef(null)
  const dragListenerRef = useRef(null)
  const onPickRef = useRef(onPickLocation)
  const readOnlyRef = useRef(readOnly)
  // Skip camera recenter when the form update was triggered by this map (click/drag/GPS).
  const skipNextCenterRef = useRef(false)
  const [mapReady, setMapReady] = useState(false)
  const [mapError, setMapError] = useState('')
  const [locating, setLocating] = useState(false)

  const selected = toCoordinate({ latitude, longitude })

  useEffect(() => {
    onPickRef.current = onPickLocation
  }, [onPickLocation])

  useEffect(() => {
    readOnlyRef.current = readOnly
  }, [readOnly])

  const emitPick = useCallback((coordinate, source) => {
    if (readOnlyRef.current || !coordinate) return
    skipNextCenterRef.current = true
    onPickRef.current?.(coordinate, source)
  }, [])

  const focusCamera = useCallback((coordinate, zoom = DEFAULT_ZOOM) => {
    const map = mapRef.current
    if (!map || !coordinate) return
    // Map4D Web SDK focuses via moveCamera/panTo (setCenter is not reliable).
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
  }, [])

  const upsertMarker = useCallback(
    (coordinate, { center = false, zoom } = {}) => {
      const map4d = map4dRef.current
      const map = mapRef.current
      if (!map4d || !map || !coordinate) return

      if (markerRef.current) {
        markerRef.current.setPosition?.(coordinate)
        markerRef.current.setDraggable?.(!readOnlyRef.current)
      } else {
        const marker = new map4d.Marker({
          map,
          position: coordinate,
          title: 'Vị trí đối tác',
          draggable: !readOnlyRef.current,
          zIndex: 20,
        })
        marker.setMap?.(map)
        markerRef.current = marker

        dragListenerRef.current?.remove?.()
        dragListenerRef.current = marker.addListener?.('dragend', () => {
          emitPick(toCoordinate(marker.getPosition?.()), 'drag')
        })
      }

      if (center) focusCamera(coordinate, zoom ?? DEFAULT_ZOOM)
    },
    [emitPick, focusCamera],
  )

  useEffect(() => {
    if (!nodeRef.current || mapRef.current) return undefined
    let disposed = false

    loadMap4dSdk()
      .then((map4d) => {
        if (disposed || !nodeRef.current) return
        map4dRef.current = map4d
        const initial = selected || DEFAULT_CENTER
        const map = new map4d.Map(nodeRef.current, {
          center: initial,
          zoom: selected ? DEFAULT_ZOOM : 12,
          controls: true,
        })
        mapRef.current = map
        window.setTimeout(() => map.resize?.(), 0)

        clickListenerRef.current = map.addListener?.(
          'click',
          (args) => {
            if (readOnlyRef.current) return
            const coordinate = toCoordinate(args?.location)
            if (!coordinate) return
            upsertMarker(coordinate, { center: false })
            emitPick(coordinate, 'map')
          },
          { location: true },
        )

        if (selected) upsertMarker(selected)
        setMapReady(true)
        setMapError('')
      })
      .catch((error) => {
        if (!disposed) setMapError(error?.message || 'Không thể khởi tạo bản đồ Map4D.')
      })

    return () => {
      disposed = true
      clickListenerRef.current?.remove?.()
      dragListenerRef.current?.remove?.()
      clickListenerRef.current = null
      dragListenerRef.current = null
      markerRef.current?.setMap?.(null)
      markerRef.current = null
      mapRef.current?.destroy?.()
      mapRef.current = null
    }
    // Mount once; later coordinate sync is handled below.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  useEffect(() => {
    if (!mapReady) return
    if (!selected) {
      markerRef.current?.setMap?.(null)
      markerRef.current = null
      return
    }
    const shouldCenter = !skipNextCenterRef.current
    skipNextCenterRef.current = false
    upsertMarker(selected, {
      center: shouldCenter,
      zoom: shouldCenter ? DEFAULT_ZOOM : undefined,
    })
  }, [mapReady, selected?.lat, selected?.lng, upsertMarker])

  useEffect(() => {
    if (!mapReady || !markerRef.current) return
    markerRef.current.setDraggable?.(!readOnly)
  }, [mapReady, readOnly])

  const goToMyLocation = () => {
    if (readOnly || !navigator.geolocation) {
      setMapError(
        !navigator.geolocation
          ? 'Trình duyệt không hỗ trợ định vị.'
          : mapError,
      )
      return
    }
    setLocating(true)
    navigator.geolocation.getCurrentPosition(
      (position) => {
        const coordinate = {
          lat: position.coords.latitude,
          lng: position.coords.longitude,
        }
        // Place marker then always fly the camera to the GPS point.
        upsertMarker(coordinate, { center: true, zoom: 16 })
        // Ensure focus even if marker upsert ran before map settled.
        window.setTimeout(() => focusCamera(coordinate, 16), 50)
        emitPick(coordinate, 'gps')
        setLocating(false)
        setMapError('')
      },
      (error) => {
        setLocating(false)
        setMapError(
          error?.code === 1
            ? 'Bạn đã từ chối quyền truy cập vị trí.'
            : 'Không lấy được vị trí hiện tại.',
        )
      },
      { enableHighAccuracy: true, timeout: 12_000, maximumAge: 0 },
    )
  }

  if (!env.map4dWebApiKey && !mapError) {
    return (
      <div
        className={`flex min-h-[420px] flex-col items-center justify-center rounded-2xl border border-dashed border-neutral-200 bg-neutral-50 p-6 text-center ${className}`}
      >
        <MapPin className="mb-2 text-neutral-400" size={28} />
        <p className="text-sm font-semibold text-neutral-700">Chưa cấu hình Map4D Web API key</p>
        <p className="mt-1 text-xs text-neutral-500">
          Thiết lập MAP4D_WEB_API_KEY để hiển thị bản đồ tương tác.
        </p>
      </div>
    )
  }

  return (
    <div
      className={`relative flex min-h-[420px] flex-col overflow-hidden rounded-2xl border border-neutral-200 bg-white shadow-sm ${className}`}
    >
      <div className="flex items-start justify-between gap-3 border-b border-neutral-100 px-4 py-3">
        <div className="min-w-0">
          <p className="text-sm font-semibold text-neutral-800">Bản đồ Map4D</p>
          <p className="mt-0.5 text-xs text-neutral-500">
            {readOnly
              ? 'Vị trí đã lưu của đối tác điểm đến.'
              : 'Nhấp bản đồ hoặc kéo marker để chọn vị trí.'}
          </p>
        </div>
        {!readOnly && (
          <button
            type="button"
            onClick={goToMyLocation}
            disabled={locating || !mapReady}
            className="inline-flex shrink-0 items-center gap-1.5 rounded-xl border border-neutral-200 bg-white px-3 py-2 text-xs font-semibold text-neutral-700 transition-colors hover:bg-neutral-50 disabled:cursor-not-allowed disabled:opacity-50"
          >
            <LocateFixed size={14} className={locating ? 'animate-pulse' : ''} />
            {locating ? 'Đang lấy...' : 'Vị trí của tôi'}
          </button>
        )}
      </div>

      <div className="relative min-h-0 flex-1">
        <div ref={nodeRef} className="absolute inset-0 h-full w-full min-h-[360px]" />

        {!mapReady && !mapError && (
          <div className="absolute inset-0 grid place-items-center bg-neutral-50/80 text-sm text-neutral-500">
            Đang tải bản đồ...
          </div>
        )}

        {mapError && (
          <div className="absolute inset-x-3 bottom-3 rounded-xl border border-amber-200 bg-amber-50 px-3 py-2 text-xs text-amber-800">
            {mapError}
          </div>
        )}

        {!readOnly && mapReady && !mapError && (
          <div className="pointer-events-none absolute left-3 top-3 inline-flex items-center gap-1.5 rounded-lg bg-white/95 px-2.5 py-1.5 text-[11px] font-medium text-neutral-600 shadow-sm ring-1 ring-neutral-200">
            <Crosshair size={12} className="text-blue-500" />
            Chọn vị trí trên map
          </div>
        )}
      </div>

      {selected && (
        <div className="flex items-center gap-2 border-t border-neutral-100 bg-neutral-50/80 px-4 py-2.5 text-xs font-medium text-neutral-600">
          <MapPin size={13} className="text-blue-500" />
          <span>
            {selected.lat.toFixed(5)}, {selected.lng.toFixed(5)}
          </span>
        </div>
      )}
    </div>
  )
}

export default DestinationLocationMap
