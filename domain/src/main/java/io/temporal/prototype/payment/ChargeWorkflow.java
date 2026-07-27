// Workflow that backs the payment charge Nexus operation. It owns charging one trip: driving the
// (mocked, flaky) gateway to success via Temporal's retries, or declining non-retryably.
package io.temporal.prototype.payment;

import io.temporal.prototype.payment.models.ChargeRequest;
import io.temporal.prototype.payment.models.ChargeResult;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

@WorkflowInterface
public interface ChargeWorkflow {

    @WorkflowMethod
    ChargeResult charge(ChargeRequest request);
}
