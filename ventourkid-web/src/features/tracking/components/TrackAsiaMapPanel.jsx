import React, { useMemo } from 'react'
import Map, { Marker, Popup } from 'react-map-gl/maplibre'
import maplibregl from 'maplibre-gl'
import 'maplibre-gl/dist/maplibre-gl.css'
import { env } from '../../../core/config/env'

const STATE_COLORS = {
  ACTIVE: '#28a745',
  STALE: '#ffc107',
  OFFLINE: '#dc3545',
  LOW_BATTERY: '#fd7e14',
  REPLACED: '#6c757d',
  UNASSIGNED: '#adb5bd',
  LAST_KNOWN: '#17a2b8'
}

export default function TrackAsiaMapPanel({ locations = [] }) {
  const [popupInfo, setPopupInfo] = React.useState(null)

  const mapStyleUrl = useMemo(() => {
    const key = env.trackAsiaApiKey || 'public_test_key'
    return `https://tiles.trackasia.vn/osm/style.json?key=${key}`
  }, [])

  // Find center
  const initialViewState = useMemo(() => {
    if (locations.length > 0) {
      return {
        longitude: locations[0].lng || 106.660172,
        latitude: locations[0].lat || 10.762622,
        zoom: 12
      }
    }
    return {
      longitude: 106.660172,
      latitude: 10.762622,
      zoom: 10
    }
  }, [locations])

  return (
    <div style={{ height: '400px', width: '100%', position: 'relative', marginTop: '16px', borderRadius: '8px', overflow: 'hidden', border: '1px solid #ccc' }}>
      <Map
        mapLib={maplibregl}
        initialViewState={initialViewState}
        mapStyle={mapStyleUrl}
        style={{ width: '100%', height: '100%' }}
      >
        {locations.map((loc, i) => {
          if (!loc.lat || !loc.lng) return null;
          const color = STATE_COLORS[loc.state] || '#000';
          return (
            <Marker
              key={loc.trackerId || i}
              longitude={loc.lng}
              latitude={loc.lat}
              anchor="bottom"
              onClick={e => {
                e.originalEvent.stopPropagation();
                setPopupInfo(loc);
              }}
            >
              <div style={{
                width: '16px', height: '16px', borderRadius: '50%',
                backgroundColor: color, border: '2px solid white',
                boxShadow: '0 0 4px rgba(0,0,0,0.5)', cursor: 'pointer'
              }} />
            </Marker>
          );
        })}

        {popupInfo && (
          <Popup
            anchor="top"
            longitude={Number(popupInfo.lng)}
            latitude={Number(popupInfo.lat)}
            onClose={() => setPopupInfo(null)}
          >
            <div style={{ padding: '4px', fontSize: '12px' }}>
              <strong>{popupInfo.trackerId || 'Unknown Tracker'}</strong><br/>
              State: {popupInfo.state || 'UNKNOWN'}<br/>
              Battery: {popupInfo.batteryLevel}%<br/>
              Source: {popupInfo.sourceType}<br/>
              Last Known: {popupInfo.lastKnownAt || 'N/A'}
            </div>
          </Popup>
        )}
      </Map>
    </div>
  )
}
