// REST controller for the trip-booking workflow.
// Maps HTTP endpoints to Temporal workflow start, query, signals, and update.
package io.temporal.prototype.api;

import io.temporal.prototype.booking.models.CancelRequest;
import io.temporal.prototype.booking.models.ItineraryUpdate;
import io.temporal.prototype.booking.models.TripState;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/booking")
public class BookingController {

    private final BookingService bookingService;

    public BookingController(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    @PostMapping
    public ResponseEntity<StartBookingResponse> start(@RequestBody StartBookingRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(bookingService.start(request));
    }

    @GetMapping("/{tripId}")
    public TripState get(@PathVariable String tripId) {
        return bookingService.getTrip(tripId);
    }

    @PostMapping("/{tripId}/confirm")
    public ResponseEntity<Void> confirm(@PathVariable String tripId) {
        bookingService.confirm(tripId);
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/{tripId}/cancel")
    public ResponseEntity<Void> cancel(
            @PathVariable String tripId, @RequestBody CancelRequest request) {
        bookingService.cancel(tripId, request);
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/{tripId}/itinerary")
    public TripState updateItinerary(
            @PathVariable String tripId, @RequestBody ItineraryUpdate update) {
        return bookingService.updateItinerary(tripId, update);
    }
}
