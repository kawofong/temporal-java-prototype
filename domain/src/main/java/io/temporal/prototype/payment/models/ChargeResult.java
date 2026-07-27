// Outcome of a successful charge: the trip it paid for, the gateway charge reference, and status.
package io.temporal.prototype.payment.models;

public record ChargeResult(String tripId, String chargeId, String status) {
}
