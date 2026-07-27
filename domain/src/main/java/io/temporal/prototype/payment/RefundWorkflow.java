// Workflow that backs the payment refund Nexus operation: reverses a prior charge for a trip.
package io.temporal.prototype.payment;

import io.temporal.prototype.payment.models.RefundRequest;
import io.temporal.prototype.payment.models.RefundResult;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

@WorkflowInterface
public interface RefundWorkflow {

    @WorkflowMethod
    RefundResult refund(RefundRequest request);
}
