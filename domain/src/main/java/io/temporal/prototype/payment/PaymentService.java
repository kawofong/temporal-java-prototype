// Nexus service contract for the payment domain.
//
// The well-defined API other domains (the booking domain) call across the Nexus boundary to move
// money instead of owning payment logic. Two operations: charge and its reversal, refund.
package io.temporal.prototype.payment;

import io.temporal.prototype.payment.models.ChargeRequest;
import io.temporal.prototype.payment.models.ChargeResult;
import io.temporal.prototype.payment.models.RefundRequest;
import io.temporal.prototype.payment.models.RefundResult;
import io.nexusrpc.Operation;
import io.nexusrpc.Service;

@Service
public interface PaymentService {

    // Charges the traveler. Backed by a workflow so the (flaky) gateway interaction is durable and
    // exactly-once per trip.
    @Operation
    ChargeResult charge(ChargeRequest request);

    // Reverses a prior charge — the compensation the booking saga invokes when a later step fails.
    @Operation
    RefundResult refund(RefundRequest request);
}
