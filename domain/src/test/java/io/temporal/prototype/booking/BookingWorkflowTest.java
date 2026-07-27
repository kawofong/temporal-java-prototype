// Unit tests for BookingWorkflow on the in-process TestWorkflowEnvironment.
// Covers the happy path (reserve -> confirm -> charge -> CONFIRMED), the update + validator, and
// all three Saga compensation triggers: cancel-before-confirm, payment decline, and itinerary
// failure after a successful charge (which also refunds).
package io.temporal.prototype.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.temporal.prototype.booking.models.CancelRequest;
import io.temporal.prototype.booking.models.ItineraryUpdate;
import io.temporal.prototype.booking.models.TripRequest;
import io.temporal.prototype.booking.models.TripState;
import io.temporal.prototype.booking.models.TripStatus;
import io.temporal.prototype.payment.ChargeWorkflowImpl;
import io.temporal.prototype.payment.PaymentActivitiesImpl;
import io.temporal.prototype.payment.PaymentNexus;
import io.temporal.prototype.payment.PaymentServiceImpl;
import io.temporal.prototype.payment.RefundWorkflowImpl;
import io.temporal.api.enums.v1.IndexedValueType;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import io.temporal.client.WorkflowStub;
import io.temporal.client.WorkflowUpdateException;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BookingWorkflowTest {

    private TestWorkflowEnvironment env;

    @BeforeEach
    void setUp() {
        env = TestWorkflowEnvironment.newInstance();
        env.registerSearchAttribute(BookingSearchAttributes.TRAVELER_ID, IndexedValueType.INDEXED_VALUE_TYPE_KEYWORD);
        env.registerSearchAttribute(BookingSearchAttributes.TRIP_STATUS, IndexedValueType.INDEXED_VALUE_TYPE_KEYWORD);
        env.registerSearchAttribute(BookingSearchAttributes.DESTINATION, IndexedValueType.INDEXED_VALUE_TYPE_KEYWORD);

        Worker booking = env.newWorker(TaskQueues.BOOKING_TASK_QUEUE);
        booking.registerWorkflowImplementationTypes(BookingWorkflowImpl.class);
        booking.registerActivitiesImplementations(new BookingActivitiesImpl());

        // The payment domain the booking workflow calls over Nexus.
        Worker payment = env.newWorker(PaymentNexus.TASK_QUEUE);
        payment.registerNexusServiceImplementation(new PaymentServiceImpl());
        payment.registerWorkflowImplementationTypes(ChargeWorkflowImpl.class, RefundWorkflowImpl.class);
        payment.registerActivitiesImplementations(new PaymentActivitiesImpl());
        env.createNexusEndpoint(PaymentNexus.ENDPOINT, PaymentNexus.TASK_QUEUE);

        env.start();
    }

    @AfterEach
    void tearDown() {
        env.close();
    }

    private TripRequest request(boolean forceDecline, boolean forceItineraryFailure) {
        return new TripRequest(
            "trav-001", "Alex Rivera", "SFO", "Tokyo", "2026-09-01", "2026-09-10",
            forceDecline, forceItineraryFailure);
    }

    private BookingWorkflow start(String id, TripRequest request) {
        BookingWorkflow wf = env.getWorkflowClient().newWorkflowStub(
            BookingWorkflow.class,
            WorkflowOptions.newBuilder()
                .setTaskQueue(TaskQueues.BOOKING_TASK_QUEUE)
                .setWorkflowId("booking/" + id)
                .build());
        WorkflowClient.start(wf::bookTrip, request);
        return wf;
    }

    @Test
    void happyPathReservesConfirmsAndCharges() {
        BookingWorkflow wf = start("test-happy", request(false, false));

        TripState awaiting = awaitStatus(wf, TripStatus.AWAITING_CONFIRMATION);
        assertThat(awaiting.getFlight()).isNotNull();
        assertThat(awaiting.getHotel()).isNotNull();
        assertThat(awaiting.getTotalPrice()).isEqualTo(750);

        wf.confirm();

        TripState done = WorkflowStub.fromTyped(wf).getResult(TripState.class);
        assertThat(done.getStatus()).isEqualTo(TripStatus.CONFIRMED);
        assertThat(done.getPaymentReference()).startsWith("charge-");
        assertThat(done.isFlightCancelled()).isFalse();
        assertThat(done.isRefunded()).isFalse();
    }

    @Test
    void updateItineraryMutatesAndValidatorRejectsBlank() {
        BookingWorkflow wf = start("test-update", request(false, false));
        awaitStatus(wf, TripStatus.AWAITING_CONFIRMATION);

        TripState updated = wf.updateItinerary(new ItineraryUpdate("new@example.com", "window"));
        assertThat(updated.getContactEmail()).isEqualTo("new@example.com");
        assertThat(updated.getSeatPreference()).isEqualTo("window");

        assertThatThrownBy(() -> wf.updateItinerary(new ItineraryUpdate("  ", null)))
            .isInstanceOf(WorkflowUpdateException.class);
    }

    @Test
    void cancelBeforeConfirmCompensatesReservations() {
        BookingWorkflow wf = start("test-cancel", request(false, false));
        awaitStatus(wf, TripStatus.AWAITING_CONFIRMATION);

        wf.cancel(new CancelRequest("changed plans"));

        TripState done = WorkflowStub.fromTyped(wf).getResult(TripState.class);
        assertThat(done.getStatus()).isEqualTo(TripStatus.CANCELLED);
        assertThat(done.isFlightCancelled()).isTrue();
        assertThat(done.isHotelReleased()).isTrue();
        assertThat(done.isRefunded()).isFalse();
        assertThat(done.getPaymentReference()).isNull();
        assertThat(done.getCancelReason()).isEqualTo("changed plans");
    }

    @Test
    void paymentDeclineCompensatesReservations() {
        BookingWorkflow wf = start("test-decline", request(true, false));
        awaitStatus(wf, TripStatus.AWAITING_CONFIRMATION);

        wf.confirm();

        TripState done = WorkflowStub.fromTyped(wf).getResult(TripState.class);
        assertThat(done.getStatus()).isEqualTo(TripStatus.FAILED);
        assertThat(done.isFlightCancelled()).isTrue();
        assertThat(done.isHotelReleased()).isTrue();
        // Charge never succeeded, so no refund compensation was registered.
        assertThat(done.isRefunded()).isFalse();
        assertThat(done.getPaymentReference()).isNull();
    }

    @Test
    void itineraryFailureAfterChargeCompensatesWithRefund() {
        BookingWorkflow wf = start("test-itin-fail", request(false, true));
        awaitStatus(wf, TripStatus.AWAITING_CONFIRMATION);

        wf.confirm();

        TripState done = WorkflowStub.fromTyped(wf).getResult(TripState.class);
        assertThat(done.getStatus()).isEqualTo(TripStatus.FAILED);
        // Charge succeeded, so the full three-step rollback runs, including a refund.
        assertThat(done.getPaymentReference()).startsWith("charge-");
        assertThat(done.isRefunded()).isTrue();
        assertThat(done.isHotelReleased()).isTrue();
        assertThat(done.isFlightCancelled()).isTrue();
    }

    // Polls the query until the workflow reaches the expected status.
    private TripState awaitStatus(BookingWorkflow wf, TripStatus expected) {
        long deadline = System.currentTimeMillis() + 10_000;
        TripState state = wf.getTrip();
        while (state.getStatus() != expected && System.currentTimeMillis() < deadline) {
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException(e);
            }
            state = wf.getTrip();
        }
        assertThat(state.getStatus()).isEqualTo(expected);
        return state;
    }
}
