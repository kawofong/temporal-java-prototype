// Service facade that starts the payment charge/refund workflows directly and awaits their result.
// These workflows are normally reached via Nexus from the booking domain; this direct entry point
// exists so the app can start and interact with every workflow (contract-parity standard).
package io.temporal.prototype.api;

import io.temporal.prototype.payment.ChargeWorkflow;
import io.temporal.prototype.payment.PaymentNexus;
import io.temporal.prototype.payment.RefundWorkflow;
import io.temporal.prototype.payment.models.ChargeRequest;
import io.temporal.prototype.payment.models.ChargeResult;
import io.temporal.prototype.payment.models.RefundRequest;
import io.temporal.prototype.payment.models.RefundResult;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class PaymentApiService {

    private static final String TASK_QUEUE = PaymentNexus.TASK_QUEUE;

    private final WorkflowClient workflowClient;

    public PaymentApiService(WorkflowClient workflowClient) {
        this.workflowClient = workflowClient;
    }

    private static String generateTripId() {
        return "pay-" + UUID.randomUUID().toString().substring(0, 8).toLowerCase();
    }

    // Start + await result: blocks until the flaky charge retries to success (or throws on decline).
    public ChargeResult charge(int amount, boolean forceDecline) {
        String tripId = generateTripId();
        ChargeWorkflow wf = workflowClient.newWorkflowStub(
            ChargeWorkflow.class,
            WorkflowOptions.newBuilder()
                .setTaskQueue(TASK_QUEUE)
                .setWorkflowId("charge/" + tripId)
                .build());
        return wf.charge(new ChargeRequest(tripId, amount, forceDecline));
    }

    public RefundResult refund(String tripId, String chargeId) {
        RefundWorkflow wf = workflowClient.newWorkflowStub(
            RefundWorkflow.class,
            WorkflowOptions.newBuilder()
                .setTaskQueue(TASK_QUEUE)
                .setWorkflowId("refund/" + tripId)
                .build());
        return wf.refund(new RefundRequest(tripId, chargeId));
    }
}
