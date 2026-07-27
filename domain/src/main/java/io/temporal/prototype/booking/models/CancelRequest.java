// Payload of the cancel signal: why the traveler is cancelling the trip.
package io.temporal.prototype.booking.models;

public record CancelRequest(String reason) {
}
