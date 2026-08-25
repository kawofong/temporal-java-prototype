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

// RuleWorkflow (entity) — /api/v1/rules. One long-lived run per rule; edits/delete are updates that
// each return the post-sync RuleState. forceContinueAsNew is a signal; list is Visibility-backed;
// copy is API-level (no workflow).
export const rule = {
  // start: @WorkflowMethod runRule(RuleState) <- StartRuleRequest{ruleId, condition, consequence, description}
  start: (req) => request('POST', '/api/v1/rules', req),
  // list (Visibility): GET /api/v1/rules[?status=ACTIVE|INACTIVE] -> [RuleSummary{ruleId, status}]
  list: (status) => request('GET', status ? `/api/v1/rules?status=${status}` : '/api/v1/rules'),
  // query: @QueryMethod getRule() -> RuleState
  getRule: (ruleId) => request('GET', `/api/v1/rules/${ruleId}`),
  // update: @UpdateMethod updateCondition(FieldUpdate{value}) -> RuleState
  updateCondition: (ruleId, value) =>
    request('POST', `/api/v1/rules/${ruleId}/updateCondition`, { value }),
  // update: @UpdateMethod updateConsequence(FieldUpdate{value}) -> RuleState
  updateConsequence: (ruleId, value) =>
    request('POST', `/api/v1/rules/${ruleId}/updateConsequence`, { value }),
  // update: @UpdateMethod updateDescription(FieldUpdate{value}) -> RuleState (blank clears it)
  updateDescription: (ruleId, value) =>
    request('POST', `/api/v1/rules/${ruleId}/updateDescription`, { value }),
  // update: @UpdateMethod deleteRule() -> RuleState (INACTIVE)
  deleteRule: (ruleId) => request('POST', `/api/v1/rules/${ruleId}/deleteRule`),
  // signal: @SignalMethod forceContinueAsNew() — rolls the entity onto a fresh run (202, no body)
  forceContinueAsNew: (ruleId) =>
    request('POST', `/api/v1/rules/${ruleId}/forceContinueAsNew`),
  // copy (API-level): POST /api/v1/rules/{ruleId}/copy -> StartRuleResponse{ruleId} (new id)
  copy: (ruleId) => request('POST', `/api/v1/rules/${ruleId}/copy`),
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
