// Request body to run a payment charge directly (outside the booking flow): amount + a demo
// decline flag. The trip id is generated server-side.
package io.temporal.prototype.api;

public record ChargeApiRequest(int amount, boolean forceDecline) {
}
