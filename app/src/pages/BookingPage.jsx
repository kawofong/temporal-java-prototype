// Trip Booking workflow page: start a trip, watch it (query), update the itinerary, and
// confirm/cancel (signals). Drives BookingWorkflow through app/src/api.js.
import { useEffect, useRef, useState } from 'react'
import Layout from '../components/Layout.jsx'
import { booking } from '../api.js'

const TERMINAL = ['CONFIRMED', 'CANCELLED', 'FAILED']

const STATUS_CLASS = {
  VALIDATING: 'badge--info',
  RESERVING: 'badge--info',
  AWAITING_CONFIRMATION: 'badge--warning',
  CHARGING: 'badge--pink',
  CONFIRMED: 'badge--success',
  CANCELLED: 'badge--danger',
  FAILED: 'badge--danger',
}

export default function BookingPage() {
  const [form, setForm] = useState({
    travelerId: 'trav-001',
    travelerName: 'Alex Rivera',
    origin: 'SFO',
    destination: 'Tokyo',
    departDate: '2026-09-01',
    returnDate: '2026-09-10',
    forcePaymentDecline: false,
    forceItineraryFailure: false,
  })
  const [tripId, setTripId] = useState(null)
  const [trip, setTrip] = useState(null)
  const [error, setError] = useState(null)
  const [email, setEmail] = useState('alex@example.com')
  const [seat, setSeat] = useState('aisle')
  const pollRef = useRef(null)

  // Query the trip state on an interval until it reaches a terminal status.
  useEffect(() => {
    if (!tripId) return undefined
    const tick = async () => {
      try {
        const state = await booking.getTrip(tripId)
        setTrip(state)
        if (TERMINAL.includes(state.status)) clearInterval(pollRef.current)
      } catch (e) {
        setError(e.message)
      }
    }
    tick()
    pollRef.current = setInterval(tick, 1000)
    return () => clearInterval(pollRef.current)
  }, [tripId])

  const set = (k) => (e) =>
    setForm({ ...form, [k]: e.target.type === 'checkbox' ? e.target.checked : e.target.value })

  const start = async () => {
    setError(null)
    setTrip(null)
    try {
      const res = await booking.start(form)
      setTripId(res.tripId)
    } catch (e) {
      setError(e.message)
    }
  }

  const call = (fn) => async () => {
    setError(null)
    try {
      await fn()
    } catch (e) {
      setError(e.message)
    }
  }

  const status = trip?.status
  const awaiting = status === 'AWAITING_CONFIRMATION'
  const running = tripId && !TERMINAL.includes(status)

  return (
    <Layout title="TRIP BOOKING" subtitle="BOOKING &rsaquo; PAYMENT (NEXUS) &rsaquo; SAGA">
      <main className="grid">
        {/* START — POST /api/v1/booking */}
        <section className="panel">
          <h2 className="panel-title">NEW TRIP</h2>
          {[
            ['travelerName', 'TRAVELER'],
            ['origin', 'FROM'],
            ['destination', 'TO'],
            ['departDate', 'DEPART'],
            ['returnDate', 'RETURN'],
          ].map(([k, label]) => (
            <div key={k}>
              <label className="field-label" htmlFor={k}>{label}</label>
              <input id={k} className="input" value={form[k]} onChange={set(k)} />
            </div>
          ))}
          <label className="check">
            <input type="checkbox" checked={form.forcePaymentDecline} onChange={set('forcePaymentDecline')} />
            force payment decline (saga: cancel flight + release hotel)
          </label>
          <label className="check">
            <input type="checkbox" checked={form.forceItineraryFailure} onChange={set('forceItineraryFailure')} />
            force itinerary failure (saga: refund + release + cancel)
          </label>
          <button className="btn btn--primary" onClick={start}>▶ BOOK TRIP</button>
        </section>

        {/* QUERY — GET /api/v1/booking/{tripId} (polled) */}
        {tripId && (
          <section className="panel">
            <div className="panel-head">
              <h2 className="panel-title">TRIP {tripId}</h2>
              <span className={`badge ${STATUS_CLASS[status] ?? ''}`}>{status ?? '…'}</span>
            </div>
            <div className="detail"><span>flight</span><span>{trip?.flight ? `${trip.flight.flightNumber} ($${trip.flight.price})` : '…'}</span></div>
            <div className="detail"><span>hotel</span><span>{trip?.hotel ? `${trip.hotel.hotelName} ($${trip.hotel.price})` : '…'}</span></div>
            <div className="detail"><span>total</span><span>{trip?.totalPrice ? `$${trip.totalPrice}` : '…'}</span></div>
            {trip?.paymentReference && (
              <div className="detail"><span>payment</span><span>{trip.paymentReference}</span></div>
            )}
            {(trip?.flightCancelled || trip?.hotelReleased || trip?.refunded) && (
              <div className="result">
                SAGA COMPENSATED
                <code>
                  {trip.refunded ? 'refund ' : ''}
                  {trip.hotelReleased ? 'release-hotel ' : ''}
                  {trip.flightCancelled ? 'cancel-flight' : ''}
                </code>
              </div>
            )}
            {trip?.cancelReason && (
              <div className="detail"><span>reason</span><span>{trip.cancelReason}</span></div>
            )}
          </section>
        )}

        {/* SIGNALS + UPDATE */}
        {running && (
          <section className="panel">
            <h2 className="panel-title">INTERACT</h2>

            {/* UPDATE — POST /{tripId}/itinerary (validated) */}
            <div className="action">
              <label className="field-label">
                UPDATE ITINERARY <span className="tag tag--update">update</span>
              </label>
              <input className="input" value={email} onChange={(e) => setEmail(e.target.value)} placeholder="contact email" />
              <input className="input" value={seat} onChange={(e) => setSeat(e.target.value)} placeholder="seat preference" />
              <button
                className="btn btn--gold"
                disabled={!awaiting}
                onClick={call(() => booking.updateItinerary(tripId, { contactEmail: email, seatPreference: seat }))}
              >
                ✎ UPDATE
              </button>
            </div>

            <hr className="divider" />

            {/* SIGNALS — confirm / cancel */}
            <div className="action">
              <label className="field-label">
                DECISION <span className="tag tag--signal">signal</span>
              </label>
              <button className="btn btn--primary" disabled={!awaiting} onClick={call(() => booking.confirm(tripId))}>
                ✓ CONFIRM &amp; PAY
              </button>
              <button className="btn btn--gold" disabled={!awaiting} onClick={call(() => booking.cancel(tripId, 'changed my mind'))}>
                ✗ CANCEL
              </button>
              {!awaiting && <p className="hint">Enabled once flight + hotel are reserved (AWAITING_CONFIRMATION).</p>}
            </div>
          </section>
        )}

        {error && <p className="error">⚠ {error}</p>}
      </main>
    </Layout>
  )
}
