// Tests the PaymentApiService facade against an in-process TestWorkflowEnvironment: charging
// (flaky, retries to success) and refunding via direct workflow starts.
package io.temporal.prototype.api;

import static org.assertj.core.api.Assertions.assertThat;

import io.temporal.prototype.payment.ChargeWorkflowImpl;
import io.temporal.prototype.payment.PaymentActivitiesImpl;
import io.temporal.prototype.payment.PaymentNexus;
import io.temporal.prototype.payment.RefundWorkflowImpl;
import io.temporal.prototype.payment.models.ChargeResult;
import io.temporal.prototype.payment.models.RefundResult;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PaymentApiServiceTest {

    private TestWorkflowEnvironment env;
    private PaymentApiService service;

    @BeforeEach
    void setUp() {
        env = TestWorkflowEnvironment.newInstance();
        // Direct workflow starts (not via Nexus), so only the workflows + activity need registering.
        Worker worker = env.newWorker(PaymentNexus.TASK_QUEUE);
        worker.registerWorkflowImplementationTypes(ChargeWorkflowImpl.class, RefundWorkflowImpl.class);
        worker.registerActivitiesImplementations(new PaymentActivitiesImpl());
        env.start();
        service = new PaymentApiService(env.getWorkflowClient());
    }

    @AfterEach
    void tearDown() {
        env.close();
    }

    @Test
    void chargeThenRefund() {
        ChargeResult charge = service.charge(750, false);
        assertThat(charge.status()).isEqualTo("SUCCEEDED");
        assertThat(charge.chargeId()).startsWith("charge-");

        RefundResult refund = service.refund(charge.tripId(), charge.chargeId());
        assertThat(refund.status()).isEqualTo("REFUNDED");
        assertThat(refund.refundId()).startsWith("refund-");
    }
}
