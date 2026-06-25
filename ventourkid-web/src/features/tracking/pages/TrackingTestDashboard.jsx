import React, { useState } from 'react'
import { trackingApi } from '../api/trackingApi'
import { axiosClient } from '../../../core/network/axiosClient'
import TrackAsiaMapPanel from '../components/TrackAsiaMapPanel'

const Card = ({ title, children }) => (
  <div style={{ border: '1px solid #ccc', borderRadius: '8px', padding: '16px', marginBottom: '16px' }}>
    <h3 style={{ marginTop: 0, borderBottom: '1px solid #eee', paddingBottom: '8px' }}>{title}</h3>
    {children}
  </div>
)

const InputField = ({ label, value, onChange, type = 'text', options = null }) => (
  <div style={{ marginBottom: '8px', display: 'flex', flexDirection: 'column' }}>
    <label style={{ fontSize: '14px', marginBottom: '4px', fontWeight: 'bold' }}>{label}</label>
    {options ? (
      <select value={value} onChange={e => onChange(e.target.value)} style={{ padding: '8px', borderRadius: '4px', border: '1px solid #ccc' }}>
        {options.map(o => <option key={o.value} value={o.value}>{o.label}</option>)}
      </select>
    ) : (
      <input type={type} value={value} onChange={e => onChange(e.target.value)} style={{ padding: '8px', borderRadius: '4px', border: '1px solid #ccc' }} />
    )}
  </div>
)

const ResponseDisplay = ({ loading, response, error }) => {
  if (loading) return <div style={{ color: 'blue', marginTop: '8px' }}>Loading...</div>
  if (error) return (
    <div style={{ color: 'red', marginTop: '8px', backgroundColor: '#fee', padding: '8px', borderRadius: '4px' }}>
      <strong>Error {error.status || 'Unknown'}:</strong> {error.message}
      {error.details && (
        <details style={{ marginTop: '4px' }}>
          <summary>Raw Details</summary>
          <pre style={{ fontSize: '12px', whiteSpace: 'pre-wrap' }}>{JSON.stringify(error.details, null, 2)}</pre>
        </details>
      )}
    </div>
  )
  if (response) return (
    <div style={{ color: 'green', marginTop: '8px', backgroundColor: '#efe', padding: '8px', borderRadius: '4px' }}>
      <strong>Success:</strong>
      <details style={{ marginTop: '4px' }} open>
        <summary>Response JSON</summary>
        <pre style={{ fontSize: '12px', whiteSpace: 'pre-wrap' }}>{JSON.stringify(response, null, 2)}</pre>
      </details>
    </div>
  )
  return null
}

const TelemetrySender = () => {
  const [deviceCode, setDeviceCode] = useState('DEV_TEST_001')
  const [secret, setSecret] = useState('demo_secret')
  const [sourceType, setSourceType] = useState('GPS')
  const [lat, setLat] = useState('10.762622') // Fake coordinates (HCMC)
  const [lng, setLng] = useState('106.660172')
  const [batteryLevel, setBatteryLevel] = useState('85')
  const [signalQuality, setSignalQuality] = useState('GOOD')
  
  const [loading, setLoading] = useState(false)
  const [res, setRes] = useState(null)
  const [err, setErr] = useState(null)

  const handleSend = async () => {
    setLoading(true); setRes(null); setErr(null);
    try {
      const payload = {
        deviceCode, secret, sourceType, 
        lat: parseFloat(lat), lng: parseFloat(lng),
        batteryLevel: parseInt(batteryLevel, 10),
        signalQuality
      }
      const response = await trackingApi.sendTelemetry(payload)
      setRes(response.data || { status: 'OK' })
    } catch (e) {
      setErr(e)
    } finally {
      setLoading(false)
    }
  }

  return (
    <Card title="A. Synthetic Telemetry Sender">
      <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '16px' }}>
        <InputField label="Device Code" value={deviceCode} onChange={setDeviceCode} />
        <InputField label="Device Secret" value={secret} onChange={setSecret} />
        <InputField label="Source Type" value={sourceType} onChange={setSourceType} options={[
          {label: 'GPS', value: 'GPS'}, {label: 'LBS', value: 'LBS'}, {label: 'LAST_KNOWN', value: 'LAST_KNOWN'}
        ]} />
        <InputField label="Signal Quality" value={signalQuality} onChange={setSignalQuality} options={[
          {label: 'EXCELLENT', value: 'EXCELLENT'}, {label: 'GOOD', value: 'GOOD'}, {label: 'POOR', value: 'POOR'}
        ]} />
        <InputField label="Latitude" value={lat} onChange={setLat} type="number" />
        <InputField label="Longitude" value={lng} onChange={setLng} type="number" />
        <InputField label="Battery Level (%)" value={batteryLevel} onChange={setBatteryLevel} type="number" />
      </div>
      <button onClick={handleSend} style={{ padding: '8px 16px', marginTop: '16px', backgroundColor: '#0056b3', color: 'white', border: 'none', borderRadius: '4px', cursor: 'pointer' }}>Send Telemetry</button>
      <ResponseDisplay loading={loading} response={res} error={err} />
    </Card>
  )
}

const VehicleViewer = () => {
  const [tourId, setTourId] = useState('TOUR_DEMO_123')
  const [loading, setLoading] = useState(false)
  const [res, setRes] = useState(null)
  const [err, setErr] = useState(null)

  const handleLoad = async () => {
    setLoading(true); setRes(null); setErr(null);
    try {
      const response = await trackingApi.getVehicleLocation(tourId)
      setRes(response.data)
    } catch (e) {
      setErr(e)
    } finally {
      setLoading(false)
    }
  }

  return (
    <Card title="B. Vehicle / Group Tracker Viewer">
      <InputField label="Tour ID" value={tourId} onChange={setTourId} />
      <button onClick={handleLoad} style={{ padding: '8px 16px', marginTop: '8px', backgroundColor: '#0056b3', color: 'white', border: 'none', borderRadius: '4px', cursor: 'pointer' }}>Load Vehicle Location</button>
      <ResponseDisplay loading={loading} response={res} error={err} />
      {res && res.trackerId && <TrackAsiaMapPanel locations={[res]} />}
    </Card>
  )
}

const TargetViewer = () => {
  const [targetId, setTargetId] = useState('TARGET_DEMO_456')
  const [loading, setLoading] = useState(false)
  const [res, setRes] = useState(null)
  const [err, setErr] = useState(null)

  const handleLoad = async () => {
    setLoading(true); setRes(null); setErr(null);
    try {
      const response = await trackingApi.getTargetLocation(targetId)
      setRes(response.data)
    } catch (e) {
      setErr(e)
    } finally {
      setLoading(false)
    }
  }

  return (
    <Card title="C. Target Tracker Viewer">
      <InputField label="Target ID" value={targetId} onChange={setTargetId} />
      <button onClick={handleLoad} style={{ padding: '8px 16px', marginTop: '8px', backgroundColor: '#0056b3', color: 'white', border: 'none', borderRadius: '4px', cursor: 'pointer' }}>Load Target Location</button>
      <ResponseDisplay loading={loading} response={res} error={err} />
      {res && res.trackerId && <TrackAsiaMapPanel locations={[res]} />}
    </Card>
  )
}

const SecurityTestPanel = () => {
  const [trackerId, setTrackerId] = useState('RAW_TRACKER_789')
  const [loading, setLoading] = useState(false)
  const [res, setRes] = useState(null)
  const [err, setErr] = useState(null)

  const testRawLocationAuth = async () => {
    setLoading(true); setRes(null); setErr(null);
    try {
      const response = await trackingApi.getRawLocation(trackerId)
      setRes(response.data)
    } catch (e) {
      setErr(e)
    } finally {
      setLoading(false)
    }
  }
  
  const testUnauthenticated = async () => {
    setLoading(true); setRes(null); setErr(null);
    try {
      // Force an unauthenticated call by not using the configured axiosClient with interceptors
      const plainFetch = await fetch('/api/v1/tracking/target/TEST_UNAUTH', {
        headers: { 'Accept': 'application/json' }
      })
      if (!plainFetch.ok) throw { status: plainFetch.status, message: plainFetch.statusText }
      const data = await plainFetch.json()
      setRes(data)
    } catch (e) {
      setErr(e)
    } finally {
      setLoading(false)
    }
  }

  return (
    <Card title="D. Security / Error Test Panel">
      <div style={{ display: 'flex', flexDirection: 'column', gap: '8px', alignItems: 'flex-start' }}>
        <div style={{ display: 'flex', gap: '8px', alignItems: 'center' }}>
          <InputField label="Raw Tracker ID" value={trackerId} onChange={setTrackerId} />
          <button onClick={testRawLocationAuth} style={{ padding: '8px 16px', marginTop: '16px', backgroundColor: '#dc3545', color: 'white', border: 'none', borderRadius: '4px', cursor: 'pointer' }}>Test Unauthorized Role (Raw GPS)</button>
        </div>
        <button onClick={testUnauthenticated} style={{ padding: '8px 16px', backgroundColor: '#dc3545', color: 'white', border: 'none', borderRadius: '4px', cursor: 'pointer' }}>Test Unauthenticated Request</button>
        <small style={{ color: '#666' }}>Note: 401 Unauthenticated and 403 Forbidden scenarios are expected to produce errors.</small>
      </div>
      <ResponseDisplay loading={loading} response={res} error={err} />
    </Card>
  )
}

export default function TrackingTestDashboard() {
  return (
    <div style={{ padding: '24px', maxWidth: '800px', margin: '0 auto', fontFamily: 'sans-serif' }}>
      <h1 style={{ marginBottom: '8px' }}>Tracking GPS/LBS Test Dashboard</h1>
      <p style={{ color: '#666', marginBottom: '24px' }}>Internal testing dashboard for the VentourKids Tracking module. Data displayed here is synthetic/stubbed.</p>
      
      <TelemetrySender />
      <VehicleViewer />
      <TargetViewer />
      <SecurityTestPanel />
    </div>
  )
}
