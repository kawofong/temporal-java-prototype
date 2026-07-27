// A held hotel reservation returned by the reserveHotel activity. The reservationId is the handle
// the compensating releaseHotel activity uses to undo it.
package io.temporal.prototype.booking.models;

public record HotelReservation(String reservationId, String hotelName, int price) {
}
