// Request to the refund Nexus operation: reverse a prior charge for a trip. chargeId ties the
// refund to the charge it reverses; tripId keys the refund workflow run.
package io.temporal.prototype.payment.models;

public record RefundRequest(String tripId, String chargeId) {
}
