// Workflow interface for the trip-booking process: validate, reserve flight + hotel in parallel,
// wait for the traveler to confirm the price, then charge across the payment Nexus boundary — with
// a Saga that compensates (cancel flight / release hotel / refund) if the traveler cancels or a
// later step fails.
package io.temporal.prototype.booking;

import io.temporal.prototype.booking.models.CancelRequest;
import io.temporal.prototype.booking.models.ItineraryUpdate;
import io.temporal.prototype.booking.models.TripRequest;
import io.temporal.prototype.booking.models.TripState;
import io.temporal.workflow.QueryMethod;
import io.temporal.workflow.SignalMethod;
import io.temporal.workflow.UpdateMethod;
import io.temporal.workflow.UpdateValidatorMethod;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

@WorkflowInterface
public interface BookingWorkflow {

    @WorkflowMethod
    TripState bookTrip(TripRequest request);

    // Human-in-the-loop: the traveler approves the quoted price. Idempotent (first confirm wins).
    @SignalMethod
    void confirm();

    // Human-in-the-loop: the traveler cancels before confirming. Triggers Saga compensation.
    @SignalMethod
    void cancel(CancelRequest request);

    // Update: change traveler-facing details while the trip is still awaiting confirmation. Returns
    // the updated state; the validator rejects the change once the trip is confirmed/cancelled.
    @UpdateMethod
    TripState updateItinerary(ItineraryUpdate update);

    @UpdateValidatorMethod(updateName = "updateItinerary")
    void validateUpdateItinerary(ItineraryUpdate update);

    @QueryMethod
    TripState getTrip();
}
