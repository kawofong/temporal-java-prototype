// Request body to run a payment refund directly: the trip and the charge reference to reverse.
package io.temporal.prototype.api;

public record RefundApiRequest(String tripId, String chargeId) {
}
