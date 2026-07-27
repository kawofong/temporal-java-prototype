// Charge workflow: calls the payment gateway activity, relying on the default retry policy to drive
// the flaky gateway to success (or surfacing a non-retryable decline to the caller).
package io.temporal.prototype.payment;

import io.temporal.prototype.payment.models.ChargeRequest;
import io.temporal.prototype.payment.models.ChargeResult;
import io.temporal.activity.ActivityOptions;
import io.temporal.spring.boot.WorkflowImpl;
import io.temporal.workflow.Workflow;
import java.time.Duration;

@WorkflowImpl(taskQueues = PaymentNexus.TASK_QUEUE)
public class ChargeWorkflowImpl implements ChargeWorkflow {

    // No RetryOptions set — the default policy drives the flaky gateway to eventual success. A
    // non-retryable decline (forceDecline) is not retried and fails the workflow immediately.
    private final PaymentActivities activities = Workflow.newActivityStub(
        PaymentActivities.class,
        ActivityOptions.newBuilder()
            .setStartToCloseTimeout(Duration.ofSeconds(5))
            .build());

    @Override
    public ChargeResult charge(ChargeRequest request) {
        String chargeId = activities.chargeCard(
            request.tripId(), request.amount(), request.forceDecline());
        return new ChargeResult(request.tripId(), chargeId, "SUCCEEDED");
    }
}
