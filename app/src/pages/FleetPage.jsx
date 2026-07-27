// Fleet Analysis workflow page: start an analysis for a region and watch it (query) as it steps
// through querying battery sites, running the telemetry query, and creating the ticket + alarm on
// the flaky service desk. Drives FleetAnalysisWorkflow through app/src/api.js.
import { useEffect, useRef, useState } from 'react'
import Layout from '../components/Layout.jsx'
import { fleet } from '../api.js'

const TERMINAL = ['COMPLETED']

const STATUS_CLASS = {
  QUERYING_SITES: 'badge--info',
  EXECUTING_TELEMETRY: 'badge--info',
  CREATING_TICKET: 'badge--warning',
  CREATING_ALARM: 'badge--pink',
  COMPLETED: 'badge--success',
}

export default function FleetPage() {
  const [region, setRegion] = useState('us-west')
  const [analysisId, setAnalysisId] = useState(null)
  const [state, setState] = useState(null)
  const [error, setError] = useState(null)
  const pollRef = useRef(null)

  // Query the analysis state on an interval until it reaches a terminal status.
  useEffect(() => {
    if (!analysisId) return undefined
    const tick = async () => {
      try {
        const s = await fleet.getStatus(analysisId)
        setState(s)
        if (TERMINAL.includes(s.status)) clearInterval(pollRef.current)
      } catch (e) {
        setError(e.message)
      }
    }
    tick()
    pollRef.current = setInterval(tick, 1000)
    return () => clearInterval(pollRef.current)
  }, [analysisId])

  const start = async () => {
    setError(null)
    setState(null)
    try {
      const res = await fleet.start(region)
      setAnalysisId(res.analysisId)
    } catch (e) {
      setError(e.message)
    }
  }

  const status = state?.status

  return (
    <Layout title="FLEET ANALYSIS" subtitle="BATTERY DB &rsaquo; TELEMETRY &rsaquo; SERVICE DESK">
      <main className="grid">
        {/* START — POST /api/v1/fleet */}
        <section className="panel">
          <h2 className="panel-title">NEW ANALYSIS</h2>
          <label className="field-label" htmlFor="region">REGION</label>
          <input id="region" className="input" value={region} onChange={(e) => setRegion(e.target.value)} />
          <button className="btn btn--primary" onClick={start}>▶ RUN ANALYSIS</button>
          <p className="hint">Normally started daily by a Temporal schedule; this runs one ad-hoc.</p>
        </section>

        {/* QUERY — GET /api/v1/fleet/{analysisId} (polled) */}
        {analysisId && (
          <section className="panel">
            <div className="panel-head">
              <h2 className="panel-title">ANALYSIS</h2>
              <span className={`badge ${STATUS_CLASS[status] ?? ''}`}>{status ?? '…'}</span>
            </div>
            <div className="detail"><span>region</span><span>{state?.region ?? '…'}</span></div>
            <div className="detail"><span>sites</span><span>{state?.sites ? state.sites.length : '…'}</span></div>
            <div className="detail">
              <span>failing devices</span>
              <span>{state?.telemetry ? state.telemetry.failingDeviceCount : '…'}</span>
            </div>
            {state?.ticket && (
              <div className="detail"><span>ticket</span><span>{state.ticket.ticketId}</span></div>
            )}
            {state?.alarm && (
              <div className="detail"><span>alarm</span><span>{state.alarm.alarmId} ({state.alarm.severity})</span></div>
            )}
          </section>
        )}

        {error && <p className="error">⚠ {error}</p>}
      </main>
    </Layout>
  )
}
