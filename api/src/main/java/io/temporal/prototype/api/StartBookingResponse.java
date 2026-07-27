// Response returned when a trip booking is started: the generated trip id (also the workflow id
// suffix, used as the path id for subsequent calls) and a short message.
package io.temporal.prototype.api;

public record StartBookingResponse(String tripId, String message) {
}
