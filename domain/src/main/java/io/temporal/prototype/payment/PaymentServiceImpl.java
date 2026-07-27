// Nexus service handler for the payment domain.
//
// @ServiceImpl binds this handler to the PaymentService contract; @NexusServiceImpl lets the Spring
// Boot worker auto-discover it on the payment task queue. Each operation is backed by a workflow
// keyed on the trip id, so a retried operation dedupes onto one run.
package io.temporal.prototype.payment;

import io.temporal.prototype.payment.models.ChargeRequest;
import io.temporal.prototype.payment.models.ChargeResult;
import io.temporal.prototype.payment.models.RefundRequest;
import io.temporal.prototype.payment.models.RefundResult;
import io.nexusrpc.handler.OperationHandler;
import io.nexusrpc.handler.OperationImpl;
import io.nexusrpc.handler.ServiceImpl;
import io.temporal.client.WorkflowOptions;
import io.temporal.nexus.Nexus;
import io.temporal.nexus.WorkflowRunOperation;
import io.temporal.spring.boot.NexusServiceImpl;
import org.springframework.stereotype.Component;

@Component
@ServiceImpl(service = PaymentService.class)
@NexusServiceImpl(taskQueues = PaymentNexus.TASK_QUEUE)
public class PaymentServiceImpl {

    @OperationImpl
    public OperationHandler<ChargeRequest, ChargeResult> charge() {
        return WorkflowRunOperation.fromWorkflowMethod(
            (context, details, request) ->
                Nexus.getOperationContext()
                    .getWorkflowClient()
                    .newWorkflowStub(
                        ChargeWorkflow.class,
                        WorkflowOptions.newBuilder()
                            .setWorkflowId("charge/" + request.tripId())
                            .build())
                    ::charge);
    }

    @OperationImpl
    public OperationHandler<RefundRequest, RefundResult> refund() {
        return WorkflowRunOperation.fromWorkflowMethod(
            (context, details, request) ->
                Nexus.getOperationContext()
                    .getWorkflowClient()
                    .newWorkflowStub(
                        RefundWorkflow.class,
                        WorkflowOptions.newBuilder()
                            .setWorkflowId("refund/" + request.tripId())
                            .build())
                    ::refund);
    }
}
