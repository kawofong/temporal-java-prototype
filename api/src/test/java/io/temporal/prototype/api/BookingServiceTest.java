// Tests the BookingService WorkflowClient facade against an in-process TestWorkflowEnvironment:
// starting a trip, querying, updating the itinerary, confirming, and input validation.
package io.temporal.prototype.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.temporal.prototype.booking.BookingActivitiesImpl;
import io.temporal.prototype.booking.BookingSearchAttributes;
import io.temporal.prototype.booking.BookingWorkflow;
import io.temporal.prototype.booking.BookingWorkflowImpl;
import io.temporal.prototype.booking.TaskQueues;
import io.temporal.prototype.booking.models.ItineraryUpdate;
import io.temporal.prototype.booking.models.TripState;
import io.temporal.prototype.booking.models.TripStatus;
import io.temporal.prototype.payment.ChargeWorkflowImpl;
import io.temporal.prototype.payment.PaymentActivitiesImpl;
import io.temporal.prototype.payment.PaymentNexus;
import io.temporal.prototype.payment.PaymentServiceImpl;
import io.temporal.prototype.payment.RefundWorkflowImpl;
import io.temporal.api.enums.v1.IndexedValueType;
import io.temporal.client.WorkflowStub;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BookingServiceTest {

    private TestWorkflowEnvironment env;
    private BookingService service;

    @BeforeEach
    void setUp() {
        env = TestWorkflowEnvironment.newInstance();
        env.registerSearchAttribute(BookingSearchAttributes.TRAVELER_ID, IndexedValueType.INDEXED_VALUE_TYPE_KEYWORD);
        env.registerSearchAttribute(BookingSearchAttributes.TRIP_STATUS, IndexedValueType.INDEXED_VALUE_TYPE_KEYWORD);
        env.registerSearchAttribute(BookingSearchAttributes.DESTINATION, IndexedValueType.INDEXED_VALUE_TYPE_KEYWORD);

        Worker booking = env.newWorker(TaskQueues.BOOKING_TASK_QUEUE);
        booking.registerWorkflowImplementationTypes(BookingWorkflowImpl.class);
        booking.registerActivitiesImplementations(new BookingActivitiesImpl());

        Worker payment = env.newWorker(PaymentNexus.TASK_QUEUE);
        payment.registerNexusServiceImplementation(new PaymentServiceImpl());
        payment.registerWorkflowImplementationTypes(ChargeWorkflowImpl.class, RefundWorkflowImpl.class);
        payment.registerActivitiesImplementations(new PaymentActivitiesImpl());
        env.createNexusEndpoint(PaymentNexus.ENDPOINT, PaymentNexus.TASK_QUEUE);

        env.start();
        service = new BookingService(env.getWorkflowClient());
    }

    @AfterEach
    void tearDown() {
        env.close();
    }

    private StartBookingRequest validRequest() {
        return new StartBookingRequest(
            "trav-001", "Alex Rivera", "SFO", "Tokyo", "2026-09-01", "2026-09-10", false, false);
    }

    @Test
    void startUpdateConfirmDrivesTripToConfirmed() {
        StartBookingResponse response = service.start(validRequest());
        assertThat(response.tripId()).startsWith("trip-");

        assertThat(service.getTrip(response.tripId()).getTravelerId()).isEqualTo("trav-001");

        // Update: set traveler-facing details (allowed before confirmation).
        TripState updated = service.updateItinerary(
            response.tripId(), new ItineraryUpdate("new@example.com", "aisle"));
        assertThat(updated.getContactEmail()).isEqualTo("new@example.com");

        service.confirm(response.tripId());

        BookingWorkflow wf = env.getWorkflowClient().newWorkflowStub(
            BookingWorkflow.class, BookingService.workflowId(response.tripId()));
        TripState done = WorkflowStub.fromTyped(wf).getResult(TripState.class);
        assertThat(done.getStatus()).isEqualTo(TripStatus.CONFIRMED);
    }

    @Test
    void startRejectsInvalidInput() {
        assertThatThrownBy(() -> service.start(new StartBookingRequest(
            "", "Alex", "SFO", "Tokyo", "2026-09-01", "2026-09-10", false, false)))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.start(new StartBookingRequest(
            "trav-001", "Alex", "SFO", "", "2026-09-01", "2026-09-10", false, false)))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.start(new StartBookingRequest(
            "trav-001", "Alex", "SFO", "Tokyo", "", "2026-09-10", false, false)))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
