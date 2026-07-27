// Web-layer tests for PaymentController using standalone MockMvc (no Spring context).
// Verifies the charge/refund endpoints map their requests and return the workflow results.
package io.temporal.prototype.api;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.temporal.prototype.payment.models.ChargeResult;
import io.temporal.prototype.payment.models.RefundResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class PaymentControllerTest {

    private PaymentApiService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = Mockito.mock(PaymentApiService.class);
        mockMvc = MockMvcBuilders
            .standaloneSetup(new PaymentController(service))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
    }

    @Test
    void chargeReturnsResult() throws Exception {
        when(service.charge(eq(750), eq(false)))
            .thenReturn(new ChargeResult("pay-1", "charge-pay-1", "SUCCEEDED"));
        mockMvc.perform(post("/api/v1/payment/charge")
                .contentType("application/json").content("{\"amount\":750,\"forceDecline\":false}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.chargeId").value("charge-pay-1"));
    }

    @Test
    void refundReturnsResult() throws Exception {
        when(service.refund(eq("pay-1"), eq("charge-pay-1")))
            .thenReturn(new RefundResult("pay-1", "refund-pay-1", "REFUNDED"));
        mockMvc.perform(post("/api/v1/payment/refund")
                .contentType("application/json").content("{\"tripId\":\"pay-1\",\"chargeId\":\"charge-pay-1\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("REFUNDED"));
    }
}
