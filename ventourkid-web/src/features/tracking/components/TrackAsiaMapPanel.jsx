import { useEffect, useMemo, useRef } from 'react'
import maplibregl from 'maplibre-gl'
import 'maplibre-gl/dist/maplibre-gl.css'
import { env } from '../../../core/config/env'

function normalizeLocations(locationData, locations) {
  if (Array.isArray(locations) && locations.length > 0) {
    return locations
  }
  return locationData ? [locationData] : []
}

function coordinateOf(location) {
  const latitude = Number(location?.latitude ?? location?.lat)
  const longitude = Number(location?.longitude ?? location?.lng)
  if (!Number.isFinite(latitude) || !Number.isFinite(longitude)) {
    return null
  }
  return [longitude, latitude]
}

export default function TrackAsiaMapPanel({ locationData = null, locations = [] }) {
  const mapContainerRef = useRef(null)
  const mapRef = useRef(null)
  const markersRef = useRef([])
  const sanitizedLocations = useMemo(
    () => normalizeLocations(locationData, locations),
    [locationData, locations],
  )

  useEffect(() => {
    if (!env.trackAsiaStyleUrl || !mapContainerRef.current || mapRef.current) {
      return undefined
    }

    const firstCoordinate = coordinateOf(sanitizedLocations[0]) || [106.660172, 10.762622]
    mapRef.current = new maplibregl.Map({
      container: mapContainerRef.current,
      style: env.trackAsiaStyleUrl,
      center: firstCoordinate,
      zoom: 12,
    })

    return () => {
      mapRef.current?.remove()
      mapRef.current = null
    }
  }, [sanitizedLocations])

  useEffect(() => {
    const map = mapRef.current
    if (!map) {
      return
    }

    markersRef.current.forEach((marker) => marker.remove())
    markersRef.current = []

    sanitizedLocations.forEach((location) => {
      const coordinate = coordinateOf(location)
      if (!coordinate) {
        return
      }

      const marker = new maplibregl.Marker()
        .setLngLat(coordinate)
        .setPopup(
          new maplibregl.Popup().setText(
            `${location.state ?? 'UNKNOWN'} · ${location.lastKnownAt ?? ''}`,
          ),
        )
        .addTo(map)
      markersRef.current.push(marker)
    })

    const firstCoordinate = coordinateOf(sanitizedLocations[0])
    if (firstCoordinate) {
      map.flyTo({ center: firstCoordinate, zoom: 13 })
    }
  }, [sanitizedLocations])

  if (!env.trackAsiaStyleUrl) {
    return <div>TrackAsia style URL is not configured</div>
  }

  return <div ref={mapContainerRef} style={{ width: '100%', height: 400 }} />
}
