// Trip-booking workflow implementation. Demonstrates, in one flow:
//   sequential activity (validate, issue itinerary), parallel activities (reserve flight + hotel),
//   human-in-the-loop (await + confirm/cancel signals), update (+validator), query, search
//   attributes, a cross-domain Nexus call (payment), and compensation via the Temporal Saga.
package io.temporal.prototype.booking;

import io.temporal.prototype.booking.models.CancelRequest;
import io.temporal.prototype.booking.models.FlightReservation;
import io.temporal.prototype.booking.models.HotelReservation;
import io.temporal.prototype.booking.models.ItineraryUpdate;
import io.temporal.prototype.booking.models.TripRequest;
import io.temporal.prototype.booking.models.TripState;
import io.temporal.prototype.booking.models.TripStatus;
import io.temporal.prototype.payment.PaymentNexus;
import io.temporal.prototype.payment.PaymentService;
import io.temporal.prototype.payment.models.ChargeRequest;
import io.temporal.prototype.payment.models.ChargeResult;
import io.temporal.prototype.payment.models.RefundRequest;
import io.temporal.activity.ActivityOptions;
import io.temporal.failure.TemporalFailure;
import io.temporal.spring.boot.WorkflowImpl;
import io.temporal.workflow.Async;
import io.temporal.workflow.NexusServiceOptions;
import io.temporal.workflow.Promise;
import io.temporal.workflow.Saga;
import io.temporal.workflow.Workflow;
import io.temporal.workflow.WorkflowInit;
import java.time.Duration;

@WorkflowImpl(taskQueues = TaskQueues.BOOKING_TASK_QUEUE)
public class BookingWorkflowImpl implements BookingWorkflow {

    private static final String WORKFLOW_ID_PREFIX = "booking/";

    private TripState state;
    private boolean confirmed = false;
    private boolean cancelled = false;
    private String tripId;

    private final BookingActivities activities = Workflow.newActivityStub(
        BookingActivities.class,
        ActivityOptions.newBuilder()
            .setStartToCloseTimeout(Duration.ofSeconds(10))
            .build());

    // Payment lives in its own domain; the booking workflow reaches it across a Nexus boundary
    // rather than owning payment logic. The endpoint routes to the payment task queue.
    private final PaymentService payment = Workflow.newNexusServiceStub(
        PaymentService.class,
        NexusServiceOptions.newBuilder()
            .setEndpoint(PaymentNexus.ENDPOINT)
            .build());

    @WorkflowInit
    public BookingWorkflowImpl(TripRequest request) {
        this.state = TripState.fromRequest(request);
    }

    @Override
    public TripState bookTrip(TripRequest request) {
        // Use the workflow id suffix as the trip id, so downstream ids (reservations, charge) are
        // traceable back to this run.
        String wfId = Workflow.getInfo().getWorkflowId();
        this.tripId = wfId.startsWith(WORKFLOW_ID_PREFIX)
            ? wfId.substring(WORKFLOW_ID_PREFIX.length()) : wfId;
        state.setCreatedAt(Workflow.currentTimeMillis());
        BookingSearchAttributes.upsertTravelerId(request.travelerId());
        BookingSearchAttributes.upsertDestination(request.destination());

        // ── 1. Validate (sequential activity) ────────────────────────────────────────────
        setStatus(TripStatus.VALIDATING);
        activities.validateRequest(request);

        // ── 2. Reserve flight + hotel (parallel activities) ───────────────────────────────
        // A Saga tracks the reservations so they can be undone if the traveler cancels or a later
        // step fails. Each compensation is registered once its reservation has succeeded.
        setStatus(TripStatus.RESERVING);
        Saga saga = new Saga(new Saga.Options.Builder().build());

        Promise<FlightReservation> flightPromise = Async.function(
            activities::reserveFlight, tripId, request.origin(), request.destination(), request.departDate());
        Promise<HotelReservation> hotelPromise = Async.function(
            activities::reserveHotel, tripId, request.destination(), request.returnDate());
        Promise.allOf(flightPromise, hotelPromise).get();

        FlightReservation flight = flightPromise.get();
        saga.addCompensation(() -> {
            activities.cancelFlight(flight.reservationId());
            state.setFlightCancelled(true);
        });
        HotelReservation hotel = hotelPromise.get();
        saga.addCompensation(() -> {
            activities.releaseHotel(hotel.reservationId());
            state.setHotelReleased(true);
        });

        state.setFlight(flight);
        state.setHotel(hotel);
        state.setTotalPrice(flight.price() + hotel.price());

        // ── 3. Human-in-the-loop: wait for the traveler to confirm the price or cancel ────
        setStatus(TripStatus.AWAITING_CONFIRMATION);
        Workflow.await(() -> confirmed || cancelled);
        if (cancelled) {
            saga.compensate();
            return close(TripStatus.CANCELLED);
        }

        // ── 4. Charge across the payment Nexus boundary, then issue the itinerary ─────────
        // If the charge is declined or issuing the itinerary fails, the Saga rolls everything back
        // (refund if already charged, then release hotel + cancel flight).
        try {
            setStatus(TripStatus.CHARGING);
            ChargeResult charge = payment.charge(
                new ChargeRequest(tripId, state.getTotalPrice(), request.forcePaymentDecline()));
            state.setPaymentReference(charge.chargeId());
            saga.addCompensation(() -> {
                payment.refund(new RefundRequest(tripId, charge.chargeId()));
                state.setRefunded(true);
            });

            // 5. Issue the itinerary (sequential activity).
            activities.issueItinerary(tripId, request.forceItineraryFailure());
        } catch (TemporalFailure e) {
            saga.compensate();
            return close(TripStatus.FAILED);
        }

        return close(TripStatus.CONFIRMED);
    }

    @Override
    public void confirm() {
        // Idempotent one-way confirm; ignored if the trip is already cancelled.
        if (!cancelled) {
            confirmed = true;
        }
    }

    @Override
    public void cancel(CancelRequest request) {
        // Idempotent one-way cancel; ignored if the trip is already confirmed.
        if (!confirmed) {
            cancelled = true;
            state.setCancelReason(request.reason());
        }
    }

    @Override
    public TripState updateItinerary(ItineraryUpdate update) {
        if (update.contactEmail() != null && !update.contactEmail().isBlank()) {
            state.setContactEmail(update.contactEmail());
        }
        if (update.seatPreference() != null && !update.seatPreference().isBlank()) {
            state.setSeatPreference(update.seatPreference());
        }
        return state;
    }

    @Override
    public void validateUpdateItinerary(ItineraryUpdate update) {
        if (confirmed || cancelled) {
            throw new IllegalArgumentException(
                "itinerary can only be updated before the trip is confirmed or cancelled");
        }
        boolean hasEmail = update.contactEmail() != null && !update.contactEmail().isBlank();
        boolean hasSeat = update.seatPreference() != null && !update.seatPreference().isBlank();
        if (!hasEmail && !hasSeat) {
            throw new IllegalArgumentException("provide a contactEmail or seatPreference to update");
        }
    }

    @Override
    public TripState getTrip() {
        return state;
    }

    private void setStatus(TripStatus status) {
        state.setStatus(status);
        BookingSearchAttributes.upsertTripStatus(status);
    }

    private TripState close(TripStatus status) {
        setStatus(status);
        state.setClosedAt(Workflow.currentTimeMillis());
        return state;
    }
}
