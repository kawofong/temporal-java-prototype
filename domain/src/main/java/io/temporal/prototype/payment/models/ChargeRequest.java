// Request to the charge Nexus operation. tripId is the business idempotency key (a retried
// operation dedupes onto one charge workflow run); forceDecline is a demo hook to make the charge
// fail non-retryably so the caller's saga must compensate.
package io.temporal.prototype.payment.models;

public record ChargeRequest(String tripId, int amount, boolean forceDecline) {
}
