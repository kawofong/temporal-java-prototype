// Web-layer tests for BookingController using standalone MockMvc (no Spring context, so the
// Temporal client auto-config is not loaded). Verifies request/response mapping for start, query,
// signals, and update, plus the 400 path via GlobalExceptionHandler.
package io.temporal.prototype.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.temporal.prototype.booking.models.CancelRequest;
import io.temporal.prototype.booking.models.ItineraryUpdate;
import io.temporal.prototype.booking.models.TripState;
import io.temporal.prototype.booking.models.TripStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class BookingControllerTest {

    private BookingService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = Mockito.mock(BookingService.class);
        mockMvc = MockMvcBuilders
            .standaloneSetup(new BookingController(service))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
    }

    @Test
    void startReturns201WithTripId() throws Exception {
        when(service.start(any())).thenReturn(new StartBookingResponse("trip-abc", "started"));
        mockMvc.perform(post("/api/v1/booking")
                .contentType("application/json")
                .content("{\"travelerId\":\"t1\",\"destination\":\"Tokyo\",\"departDate\":\"d1\",\"returnDate\":\"d2\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.tripId").value("trip-abc"));
    }

    @Test
    void getReturnsTrip() throws Exception {
        TripState state = new TripState();
        state.setTravelerId("t1");
        state.setStatus(TripStatus.AWAITING_CONFIRMATION);
        when(service.getTrip("trip-abc")).thenReturn(state);
        mockMvc.perform(get("/api/v1/booking/trip-abc"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("AWAITING_CONFIRMATION"));
    }

    @Test
    void confirmReturns202() throws Exception {
        mockMvc.perform(post("/api/v1/booking/trip-abc/confirm"))
            .andExpect(status().isAccepted());
        verify(service).confirm("trip-abc");
    }

    @Test
    void cancelReturns202AndSignals() throws Exception {
        mockMvc.perform(post("/api/v1/booking/trip-abc/cancel")
                .contentType("application/json").content("{\"reason\":\"nope\"}"))
            .andExpect(status().isAccepted());
        verify(service).cancel(eq("trip-abc"), any(CancelRequest.class));
    }

    @Test
    void updateItineraryReturnsState() throws Exception {
        TripState state = new TripState();
        state.setContactEmail("new@example.com");
        when(service.updateItinerary(eq("trip-abc"), any(ItineraryUpdate.class))).thenReturn(state);
        mockMvc.perform(post("/api/v1/booking/trip-abc/itinerary")
                .contentType("application/json").content("{\"contactEmail\":\"new@example.com\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.contactEmail").value("new@example.com"));
    }

    @Test
    void startWithBadInputReturns400() throws Exception {
        doThrow(new IllegalArgumentException("travelerId is required")).when(service).start(any());
        mockMvc.perform(post("/api/v1/booking")
                .contentType("application/json").content("{}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"));
    }
}
