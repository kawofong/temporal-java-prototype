// Payment Refund workflow page: start RefundWorkflow directly and await its result. Reverses a
// prior charge — supply the trip id + charge id returned by a charge (or a booking's payment ref).
import { useState } from 'react'
import Layout from '../components/Layout.jsx'
import { payment } from '../api.js'

export default function RefundPage() {
  const [tripId, setTripId] = useState('')
  const [chargeId, setChargeId] = useState('')
  const [busy, setBusy] = useState(false)
  const [result, setResult] = useState(null)
  const [error, setError] = useState(null)

  const refund = async () => {
    setError(null)
    setResult(null)
    setBusy(true)
    try {
      setResult(await payment.refund(tripId, chargeId))
    } catch (e) {
      setError(e.message)
    } finally {
      setBusy(false)
    }
  }

  return (
    <Layout title="PAYMENT REFUND" subtitle="RefundWorkflow &rsaquo; REVERSE A CHARGE">
      <main className="grid">
        <section className="panel">
          <h2 className="panel-title">NEW REFUND</h2>
          <label className="field-label" htmlFor="tripId">TRIP ID</label>
          <input id="tripId" className="input" value={tripId} onChange={(e) => setTripId(e.target.value)} placeholder="pay-xxxxxxxx" />
          <label className="field-label" htmlFor="chargeId">CHARGE ID</label>
          <input id="chargeId" className="input" value={chargeId} onChange={(e) => setChargeId(e.target.value)} placeholder="charge-…" />
          <button className="btn btn--gold" onClick={refund} disabled={busy || !tripId || !chargeId}>
            {busy ? '… WORKING' : '↩ REFUND'}
          </button>
          <p className="hint">Get the trip + charge id from the Payment Charge page.</p>
        </section>

        {result && (
          <section className="panel">
            <div className="panel-head">
              <h2 className="panel-title">RESULT</h2>
              <span className="badge badge--success">{result.status}</span>
            </div>
            <div className="detail"><span>trip</span><span>{result.tripId}</span></div>
            <div className="detail"><span>refund id</span><span>{result.refundId}</span></div>
          </section>
        )}

        {error && <p className="error">⚠ {error}</p>}
      </main>
    </Layout>
  )
}
