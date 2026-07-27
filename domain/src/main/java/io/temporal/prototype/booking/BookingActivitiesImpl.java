// Mock activity implementation for the booking domain. No external calls — each activity stands in
// for a real reservation/itinerary system so the prototype runs end-to-end. @Component is required
// for the Spring Boot starter to auto-register the handlers on the worker.
package io.temporal.prototype.booking;

import io.temporal.prototype.booking.models.FlightReservation;
import io.temporal.prototype.booking.models.HotelReservation;
import io.temporal.prototype.booking.models.TripRequest;
import io.temporal.prototype.common.DemoLatency;
import io.temporal.failure.ApplicationFailure;
import io.temporal.spring.boot.ActivityImpl;
import org.springframework.stereotype.Component;

@Component
@ActivityImpl(taskQueues = TaskQueues.BOOKING_TASK_QUEUE)
public class BookingActivitiesImpl implements BookingActivities {

    // Fixed mock prices so totals are deterministic (and testable). A real system would price live.
    private static final int FLIGHT_PRICE = 450;
    private static final int HOTEL_PRICE = 300;

    @Override
    public void validateRequest(TripRequest request) {
        DemoLatency.simulate(50, 200);
        // Mock: always valid here (the API layer rejects malformed input before the workflow starts).
    }

    @Override
    public FlightReservation reserveFlight(
            String tripId, String origin, String destination, String departDate) {
        DemoLatency.simulate(100, 500);
        return new FlightReservation("flight-" + tripId, "AA" + (100 + destination.length()), FLIGHT_PRICE);
    }

    @Override
    public void cancelFlight(String reservationId) {
        DemoLatency.simulate(100, 400);
        // Mock: releases the held flight. Idempotent by reservation id in a real system.
    }

    @Override
    public HotelReservation reserveHotel(String tripId, String destination, String returnDate) {
        DemoLatency.simulate(100, 500);
        return new HotelReservation("hotel-" + tripId, "Grand " + destination + " Hotel", HOTEL_PRICE);
    }

    @Override
    public void releaseHotel(String reservationId) {
        DemoLatency.simulate(100, 400);
        // Mock: releases the held hotel room.
    }

    @Override
    public String issueItinerary(String tripId, boolean forceFailure) {
        DemoLatency.simulate(100, 400);
        if (forceFailure) {
            // Demo hook: fail after payment already succeeded, so the saga must also refund.
            throw ApplicationFailure.newNonRetryableFailure(
                "Itinerary system unavailable for trip " + tripId, "ItineraryFailed");
        }
        return "itin-" + tripId;
    }
}
