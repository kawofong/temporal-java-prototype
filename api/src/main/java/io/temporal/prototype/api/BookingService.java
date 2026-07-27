// Service layer that facades Temporal WorkflowClient interactions for the booking workflow.
// The trip id is generated here, before the workflow starts, and used as the workflow id suffix.
package io.temporal.prototype.api;

import io.temporal.prototype.booking.BookingWorkflow;
import io.temporal.prototype.booking.TaskQueues;
import io.temporal.prototype.booking.models.CancelRequest;
import io.temporal.prototype.booking.models.ItineraryUpdate;
import io.temporal.prototype.booking.models.TripRequest;
import io.temporal.prototype.booking.models.TripState;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class BookingService {

    private static final String TASK_QUEUE = TaskQueues.BOOKING_TASK_QUEUE;
    private static final String WORKFLOW_ID_PREFIX = "booking/";

    private final WorkflowClient workflowClient;

    public BookingService(WorkflowClient workflowClient) {
        this.workflowClient = workflowClient;
    }

    public static String workflowId(String tripId) {
        return WORKFLOW_ID_PREFIX + tripId;
    }

    private static String generateTripId() {
        return "trip-" + UUID.randomUUID().toString().substring(0, 8).toLowerCase();
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    public StartBookingResponse start(StartBookingRequest req) {
        if (!hasText(req.travelerId())) {
            throw new IllegalArgumentException("travelerId is required");
        }
        if (!hasText(req.destination())) {
            throw new IllegalArgumentException("destination is required");
        }
        if (!hasText(req.departDate()) || !hasText(req.returnDate())) {
            throw new IllegalArgumentException("departDate and returnDate are required");
        }

        String tripId = generateTripId();
        TripRequest input = new TripRequest(
            req.travelerId(), req.travelerName(), req.origin(), req.destination(),
            req.departDate(), req.returnDate(),
            req.forcePaymentDecline(), req.forceItineraryFailure());

        BookingWorkflow wf = workflowClient.newWorkflowStub(
            BookingWorkflow.class,
            WorkflowOptions.newBuilder()
                .setTaskQueue(TASK_QUEUE)
                .setWorkflowId(workflowId(tripId))
                .build());
        WorkflowClient.start(wf::bookTrip, input);

        return new StartBookingResponse(
            tripId, "Trip booking started. Poll GET /api/v1/booking/" + tripId + " for progress.");
    }

    public TripState getTrip(String tripId) {
        return workflowClient.newWorkflowStub(BookingWorkflow.class, workflowId(tripId)).getTrip();
    }

    // Signal: the traveler approves the quoted price.
    public void confirm(String tripId) {
        workflowClient.newWorkflowStub(BookingWorkflow.class, workflowId(tripId)).confirm();
    }

    // Signal: the traveler cancels before confirming.
    public void cancel(String tripId, CancelRequest request) {
        workflowClient.newWorkflowStub(BookingWorkflow.class, workflowId(tripId)).cancel(request);
    }

    // Update: change traveler-facing details; the workflow validator rejects a blank/late update
    // (surfaced as a WorkflowUpdateException, mapped to HTTP 400).
    public TripState updateItinerary(String tripId, ItineraryUpdate update) {
        return workflowClient.newWorkflowStub(BookingWorkflow.class, workflowId(tripId))
            .updateItinerary(update);
    }
}
