// Request body to start a trip booking. The two force* flags are demo hooks that make the
// failure/compensation paths deterministic; real code would not expose them.
package io.temporal.prototype.api;

public record StartBookingRequest(
    String travelerId,
    String travelerName,
    String origin,
    String destination,
    String departDate,
    String returnDate,
    boolean forcePaymentDecline,
    boolean forceItineraryFailure) {
}
