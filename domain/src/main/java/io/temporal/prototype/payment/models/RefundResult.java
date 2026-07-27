// Outcome of a refund: the trip, the gateway refund reference, and status.
package io.temporal.prototype.payment.models;

public record RefundResult(String tripId, String refundId, String status) {
}
