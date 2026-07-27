// Mock activity implementation for the payment domain. No external calls — it stands in for a
// payment gateway so the prototype runs end-to-end. The charge is deliberately flaky so the demo
// shows Temporal retrying it to success; forceDecline makes it fail non-retryably instead.
// @Component is required for the Spring Boot starter to auto-register the handler.
package io.temporal.prototype.payment;

import io.temporal.prototype.common.DemoLatency;
import io.temporal.activity.Activity;
import io.temporal.failure.ApplicationFailure;
import io.temporal.spring.boot.ActivityImpl;
import org.springframework.stereotype.Component;

@Component
@ActivityImpl(taskQueues = PaymentNexus.TASK_QUEUE)
public class PaymentActivitiesImpl implements PaymentActivities {

    // chargeCard fails on earlier attempts so the demo shows Temporal retrying to success.
    private static final int CHARGE_SUCCEEDS_ON_ATTEMPT = 4;

    @Override
    public String chargeCard(String tripId, int amount, boolean forceDecline) {
        DemoLatency.simulate(100, 500);
        if (forceDecline) {
            // A declined card is a business failure, not a transient one: do not retry.
            throw ApplicationFailure.newNonRetryableFailure(
                "Card declined for trip " + tripId, "CardDeclined");
        }
        int attempt = Activity.getExecutionContext().getInfo().getAttempt();
        if (attempt < CHARGE_SUCCEEDS_ON_ATTEMPT) {
            throw new RuntimeException("Payment gateway unavailable (attempt " + attempt + ")");
        }
        return "charge-" + tripId;
    }

    @Override
    public String refundCard(String tripId, String chargeId) {
        DemoLatency.simulate(100, 400);
        return "refund-" + tripId;
    }
}
