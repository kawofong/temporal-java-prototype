// REST controller for running the payment workflows directly.
// Exposes ChargeWorkflow and RefundWorkflow so the app can start and observe them (parity standard).
package io.temporal.prototype.api;

import io.temporal.prototype.payment.models.ChargeResult;
import io.temporal.prototype.payment.models.RefundResult;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/payment")
public class PaymentController {

    private final PaymentApiService paymentApiService;

    public PaymentController(PaymentApiService paymentApiService) {
        this.paymentApiService = paymentApiService;
    }

    // Start + await result: blocks until the charge workflow completes.
    @PostMapping("/charge")
    public ChargeResult charge(@RequestBody ChargeApiRequest request) {
        return paymentApiService.charge(request.amount(), request.forceDecline());
    }

    @PostMapping("/refund")
    public RefundResult refund(@RequestBody RefundApiRequest request) {
        return paymentApiService.refund(request.tripId(), request.chargeId());
    }
}
