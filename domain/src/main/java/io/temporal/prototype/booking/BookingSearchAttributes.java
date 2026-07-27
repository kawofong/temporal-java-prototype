// Custom Visibility search attributes the booking workflow upserts.
// Each must be registered in every environment (temporal:dev mise task, demo-setup.sh, and each
// test via env.registerSearchAttribute) or the upserts hang.
package io.temporal.prototype.booking;

import io.temporal.prototype.booking.models.TripStatus;
import io.temporal.workflow.Workflow;
import java.util.Map;

public final class BookingSearchAttributes {

    public static final String TRAVELER_ID = "travelerId";
    public static final String TRIP_STATUS = "tripStatus";
    public static final String DESTINATION = "destination";

    private BookingSearchAttributes() {
    }

    public static void upsertTravelerId(String travelerId) {
        if (travelerId != null && !travelerId.isBlank()) {
            Workflow.upsertSearchAttributes(Map.of(TRAVELER_ID, travelerId));
        }
    }

    public static void upsertDestination(String destination) {
        if (destination != null && !destination.isBlank()) {
            Workflow.upsertSearchAttributes(Map.of(DESTINATION, destination));
        }
    }

    public static void upsertTripStatus(TripStatus status) {
        if (status != null) {
            Workflow.upsertSearchAttributes(Map.of(TRIP_STATUS, status.name()));
        }
    }
}
