// Payment Charge workflow page: start ChargeWorkflow directly and await its result. The gateway is
// deliberately flaky, so the call blocks while Temporal retries it to success.
import { useState } from 'react'
import Layout from '../components/Layout.jsx'
import { payment } from '../api.js'

export default function ChargePage() {
  const [amount, setAmount] = useState(750)
  const [forceDecline, setForceDecline] = useState(false)
  const [busy, setBusy] = useState(false)
  const [result, setResult] = useState(null)
  const [error, setError] = useState(null)

  const charge = async () => {
    setError(null)
    setResult(null)
    setBusy(true)
    try {
      setResult(await payment.charge(Number(amount), forceDecline))
    } catch (e) {
      setError(e.message)
    } finally {
      setBusy(false)
    }
  }

  return (
    <Layout title="PAYMENT CHARGE" subtitle="ChargeWorkflow &rsaquo; FLAKY GATEWAY + RETRIES">
      <main className="grid">
        <section className="panel">
          <h2 className="panel-title">NEW CHARGE</h2>
          <label className="field-label" htmlFor="amount">AMOUNT</label>
          <input id="amount" className="input" value={amount} onChange={(e) => setAmount(e.target.value)} />
          <label className="check">
            <input type="checkbox" checked={forceDecline} onChange={(e) => setForceDecline(e.target.checked)} />
            force decline (non-retryable — the workflow fails)
          </label>
          <button className="btn btn--gold" onClick={charge} disabled={busy}>
            {busy ? '… RETRYING' : '⚙ CHARGE'}
          </button>
          <p className="hint">Starts ChargeWorkflow and blocks until it completes.</p>
        </section>

        {result && (
          <section className="panel">
            <div className="panel-head">
              <h2 className="panel-title">RESULT</h2>
              <span className="badge badge--success">{result.status}</span>
            </div>
            <div className="detail"><span>trip</span><span>{result.tripId}</span></div>
            <div className="detail"><span>charge id</span><span>{result.chargeId}</span></div>
            <p className="hint">Use this trip + charge id on the Payment Refund page to reverse it.</p>
          </section>
        )}

        {error && <p className="error">⚠ {error}</p>}
      </main>
    </Layout>
  )
}
