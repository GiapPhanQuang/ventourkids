import { useState } from 'react'
import { trackingApi } from '../api/trackingApi'
import TrackAsiaMapPanel from '../components/TrackAsiaMapPanel'

const panelStyle = {
  padding: 16,
  border: '1px solid #dde3ea',
  borderRadius: 8,
  display: 'grid',
  gap: 12,
}

const inputStyle = {
  padding: '10px 12px',
  border: '1px solid #cbd5e1',
  borderRadius: 6,
}

const buttonStyle = {
  padding: '10px 14px',
  border: 'none',
  borderRadius: 6,
  background: '#0f766e',
  color: '#fff',
  cursor: 'pointer',
}

function unwrapData(response) {
  return response?.data?.data ?? response?.data
}

export default function TrackingTestDashboard() {
  const [operationPlanId, setOperationPlanId] = useState('')
  const [assignmentId, setAssignmentId] = useState('')
  const [locations, setLocations] = useState([])
  const [selectedLocation, setSelectedLocation] = useState(null)
  const [rawTelemetry, setRawTelemetry] = useState(null)
  const [status, setStatus] = useState('')
  const [error, setError] = useState('')

  const run = async (action) => {
    setStatus('Loading')
    setError('')
    try {
      await action()
      setStatus('Loaded')
    } catch (requestError) {
      setError(requestError?.response?.data?.error?.code || requestError.message)
      setStatus('Error')
    }
  }

  const loadVehicleLocations = () =>
    run(async () => {
      const response = await trackingApi.getVehicleLocation(operationPlanId.trim())
      const data = unwrapData(response)
      setLocations(Array.isArray(data) ? data : [])
      setSelectedLocation(null)
      setRawTelemetry(null)
    })

  const loadSelectedTracker = () =>
    run(async () => {
      const response = await trackingApi.getTargetLocation(assignmentId.trim())
      const data = unwrapData(response)
      setSelectedLocation(data && typeof data === 'object' ? data : null)
      setLocations([])
      setRawTelemetry(null)
    })

  const loadRawTelemetry = () =>
    run(async () => {
      const response = await trackingApi.getRawLocation()
      setRawTelemetry(unwrapData(response))
      setLocations([])
      setSelectedLocation(null)
    })

  const mapLocation = selectedLocation || (locations.length > 0 ? locations[0] : null)

  return (
    <main style={{ padding: 24, display: 'grid', gap: 16 }}>
      <h1 style={{ margin: 0, fontSize: 24 }}>Tracking Dashboard</h1>

      <section style={panelStyle}>
        <input
          aria-label="Operation plan ID"
          placeholder="Operation plan ID"
          value={operationPlanId}
          onChange={(event) => setOperationPlanId(event.target.value)}
          style={inputStyle}
        />
        <button type="button" onClick={loadVehicleLocations} style={buttonStyle}>
          Load vehicle tracking
        </button>
      </section>

      <section style={panelStyle}>
        <input
          aria-label="Assignment ID"
          placeholder="Selected tracker assignment ID"
          value={assignmentId}
          onChange={(event) => setAssignmentId(event.target.value)}
          style={inputStyle}
        />
        <button type="button" onClick={loadSelectedTracker} style={buttonStyle}>
          Load selected tracker
        </button>
      </section>

      <section style={panelStyle}>
        <button type="button" onClick={loadRawTelemetry} style={buttonStyle}>
          Load audited raw telemetry
        </button>
      </section>

      {status && <div>Status: {status}</div>}
      {error && <div style={{ color: '#b91c1c' }}>{error}</div>}

      {mapLocation ? (
        <TrackAsiaMapPanel locationData={mapLocation} />
      ) : (
        <div>No tracker location available</div>
      )}

      {rawTelemetry && (
        <pre style={{ whiteSpace: 'pre-wrap', fontSize: 12 }}>
          {JSON.stringify(rawTelemetry, null, 2)}
        </pre>
      )}
    </main>
  )
}
