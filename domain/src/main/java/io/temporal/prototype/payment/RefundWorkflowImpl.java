// Refund workflow: calls the gateway refund activity to reverse a charge.
package io.temporal.prototype.payment;

import io.temporal.prototype.payment.models.RefundRequest;
import io.temporal.prototype.payment.models.RefundResult;
import io.temporal.activity.ActivityOptions;
import io.temporal.spring.boot.WorkflowImpl;
import io.temporal.workflow.Workflow;
import java.time.Duration;

@WorkflowImpl(taskQueues = PaymentNexus.TASK_QUEUE)
public class RefundWorkflowImpl implements RefundWorkflow {

    private final PaymentActivities activities = Workflow.newActivityStub(
        PaymentActivities.class,
        ActivityOptions.newBuilder()
            .setStartToCloseTimeout(Duration.ofSeconds(5))
            .build());

    @Override
    public RefundResult refund(RefundRequest request) {
        String refundId = activities.refundCard(request.tripId(), request.chargeId());
        return new RefundResult(request.tripId(), refundId, "REFUNDED");
    }
}
