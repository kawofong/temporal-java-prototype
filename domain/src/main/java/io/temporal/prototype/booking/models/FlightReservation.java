// A held flight reservation returned by the reserveFlight activity. The reservationId is the
// handle the compensating cancelFlight activity uses to undo it.
package io.temporal.prototype.booking.models;

public record FlightReservation(String reservationId, String flightNumber, int price) {
}
