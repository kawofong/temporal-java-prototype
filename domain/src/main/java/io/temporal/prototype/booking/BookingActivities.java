// Activity interface for the booking domain. Each activity stands in for a real reservation system;
// implementations are mocks. reserveFlight/reserveHotel have compensating counterparts
// (cancelFlight/releaseHotel) that the workflow's Saga invokes to undo a held reservation.
package io.temporal.prototype.booking;

import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import io.temporal.prototype.booking.models.FlightReservation;
import io.temporal.prototype.booking.models.HotelReservation;
import io.temporal.prototype.booking.models.TripRequest;

@ActivityInterface
public interface BookingActivities {

    // Sequential first step: validate the trip request. Returns normally when valid.
    @ActivityMethod
    void validateRequest(TripRequest request);

    // Holds a flight for the trip and returns the reservation. Runs in parallel with reserveHotel.
    @ActivityMethod
    FlightReservation reserveFlight(String tripId, String origin, String destination, String departDate);

    // Compensation for reserveFlight.
    @ActivityMethod
    void cancelFlight(String reservationId);

    // Holds a hotel for the trip and returns the reservation. Runs in parallel with reserveFlight.
    @ActivityMethod
    HotelReservation reserveHotel(String tripId, String destination, String returnDate);

    // Compensation for reserveHotel.
    @ActivityMethod
    void releaseHotel(String reservationId);

    // Final sequential step: issue the confirmed itinerary and return its confirmation number.
    // forceFailure is a demo hook to make this step fail after a successful charge.
    @ActivityMethod
    String issueItinerary(String tripId, boolean forceFailure);
}
