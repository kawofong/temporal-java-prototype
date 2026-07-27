// Input to BookingWorkflow: who is travelling, where, and when. The two force* flags exist only to
// make the demo's failure/compensation paths deterministic (they would not exist in real code).
package io.temporal.prototype.booking.models;

public record TripRequest(
    String travelerId,
    String travelerName,
    String origin,
    String destination,
    String departDate,
    String returnDate,
    // Demo hook: make the payment charge decline (non-retryable) to trigger saga compensation.
    boolean forcePaymentDecline,
    // Demo hook: make issuing the itinerary fail after a successful charge, so compensation also
    // refunds — exercising the full three-step saga rollback.
    boolean forceItineraryFailure) {
}
