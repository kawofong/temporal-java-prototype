// Payload of the updateItinerary update: traveler-facing details that can change while the trip is
// still awaiting confirmation (they don't require re-reserving flight/hotel).
package io.temporal.prototype.booking.models;

public record ItineraryUpdate(String contactEmail, String seatPreference) {
}
