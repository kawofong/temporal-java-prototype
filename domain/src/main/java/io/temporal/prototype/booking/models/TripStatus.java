// Lifecycle status of a trip booking, mirrored into the tripStatus search attribute and returned
// by the query so callers can observe progress.
package io.temporal.prototype.booking.models;

public enum TripStatus {
    // Validating the request (a sequential activity).
    VALIDATING,
    // Reserving flight + hotel in parallel.
    RESERVING,
    // Reservations held; blocked in await waiting for the traveler to confirm or cancel.
    AWAITING_CONFIRMATION,
    // Traveler confirmed; charging payment across the Nexus boundary.
    CHARGING,
    // Trip booked and paid; itinerary issued.
    CONFIRMED,
    // Traveler cancelled before confirming; reservations compensated.
    CANCELLED,
    // A step failed after reservations (payment declined or itinerary failed); saga compensated.
    FAILED
}
