// Activity interface for the payment domain. Both activities stand in for a real payment gateway;
// tripId is the idempotency key so retries after a crash never double-charge or double-refund.
package io.temporal.prototype.payment;

import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;

@ActivityInterface
public interface PaymentActivities {

    // Charges the card and returns the gateway charge reference. forceDecline makes it fail
    // non-retryably (a declined card); otherwise it is deliberately flaky and retries to success.
    @ActivityMethod
    String chargeCard(String tripId, int amount, boolean forceDecline);

    // Reverses a charge and returns the gateway refund reference.
    @ActivityMethod
    String refundCard(String tripId, String chargeId);
}
