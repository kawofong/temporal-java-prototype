// Central API client for the app: one function per workflow interaction, grouped by workflow.
// This is the single place the app mirrors the Java workflow contracts (see the "Workflow <-> app
// contract parity" standard in CLAUDE.md). Keep every path and request/response shape here in sync
// with the api/ controllers and DTOs; App.jsx must call these functions rather than inline fetch.

// Error carrying the API's message + HTTP status, so callers can surface validator rejections.
export class ApiError extends Error {
  constructor(message, status) {
    super(message)
    this.name = 'ApiError'
    this.status = status
  }
}

async function request(method, path, body) {
  const res = await fetch(path, {
    method,
    headers: body === undefined ? undefined : { 'Content-Type': 'application/json' },
    body: body === undefined ? undefined : JSON.stringify(body),
  })
  const text = await res.text()
  const data = text ? JSON.parse(text) : null
  if (!res.ok) {
    // The API maps validation/validator failures to an ErrorResponse{error, message} with 400.
    throw new ApiError(data?.message || `HTTP ${res.status}`, res.status)
  }
  return data
}

// BookingWorkflow — /api/v1/booking
export const booking = {
  // start: @WorkflowMethod bookTrip(TripRequest) -> StartBookingResponse{tripId, message}
  start: (req) => request('POST', '/api/v1/booking', req),
  // query: @QueryMethod getTrip() -> TripState
  getTrip: (tripId) => request('GET', `/api/v1/booking/${tripId}`),
  // signal: @SignalMethod confirm()
  confirm: (tripId) => request('POST', `/api/v1/booking/${tripId}/confirm`),
  // signal: @SignalMethod cancel(CancelRequest{reason})
  cancel: (tripId, reason) => request('POST', `/api/v1/booking/${tripId}/cancel`, { reason }),
  // update: @UpdateMethod updateItinerary(ItineraryUpdate{contactEmail, seatPreference}) -> TripState
  updateItinerary: (tripId, update) =>
    request('POST', `/api/v1/booking/${tripId}/itinerary`, update),
}

// FleetAnalysisWorkflow — /api/v1/fleet
export const fleet = {
  // start: @WorkflowMethod analyzeFleet(FleetAnalysisRequest{region}) -> StartFleetAnalysisResponse{analysisId, message}
  start: (region) => request('POST', '/api/v1/fleet', { region }),
  // query: @QueryMethod getStatus() -> FleetAnalysisState
  getStatus: (analysisId) => request('GET', `/api/v1/fleet/${analysisId}`),
}

// Payment workflows — /api/v1/payment (ChargeWorkflow / RefundWorkflow).
// Normally reached via Nexus from the booking flow; exposed directly per the "every workflow is
// reachable from the app" rule. Both block on the workflow result ("await result" convention).
export const payment = {
  // start + await: @WorkflowMethod charge(ChargeRequest) -> ChargeResult
  charge: (amount, forceDecline) =>
    request('POST', '/api/v1/payment/charge', { amount, forceDecline }),
  // start + await: @WorkflowMethod refund(RefundRequest) -> RefundResult
  refund: (tripId, chargeId) =>
    request('POST', '/api/v1/payment/refund', { tripId, chargeId }),
}
