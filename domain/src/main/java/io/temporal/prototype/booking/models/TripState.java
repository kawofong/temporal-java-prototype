// Mutable state of a trip booking, returned by the query so callers can observe progress: status,
// the flight/hotel reservations, the total price the traveler confirms, the payment reference, and
// which compensations ran. A plain mutable POJO so Temporal's default Jackson converter round-trips it.
package io.temporal.prototype.booking.models;

public class TripState {

    private String travelerId;
    private String travelerName;
    private String origin;
    private String destination;
    private String departDate;
    private String returnDate;
    private String contactEmail;
    private String seatPreference;

    private TripStatus status;
    private FlightReservation flight;
    private HotelReservation hotel;
    private int totalPrice;
    private String paymentReference;
    private String cancelReason;

    // Which saga compensations ran — observable so a caller (or a test) can see the rollback.
    private boolean flightCancelled;
    private boolean hotelReleased;
    private boolean refunded;

    private long createdAt;
    private long closedAt;

    public TripState() {
    }

    // Builds the initial state from the request. Used by @WorkflowInit so an early query (before the
    // first workflow task) already sees a well-formed state.
    public static TripState fromRequest(TripRequest request) {
        TripState state = new TripState();
        state.travelerId = request.travelerId();
        state.travelerName = request.travelerName();
        state.origin = request.origin();
        state.destination = request.destination();
        state.departDate = request.departDate();
        state.returnDate = request.returnDate();
        state.status = TripStatus.VALIDATING;
        return state;
    }

    public String getTravelerId() {
        return travelerId;
    }

    public void setTravelerId(String travelerId) {
        this.travelerId = travelerId;
    }

    public String getTravelerName() {
        return travelerName;
    }

    public void setTravelerName(String travelerName) {
        this.travelerName = travelerName;
    }

    public String getOrigin() {
        return origin;
    }

    public void setOrigin(String origin) {
        this.origin = origin;
    }

    public String getDestination() {
        return destination;
    }

    public void setDestination(String destination) {
        this.destination = destination;
    }

    public String getDepartDate() {
        return departDate;
    }

    public void setDepartDate(String departDate) {
        this.departDate = departDate;
    }

    public String getReturnDate() {
        return returnDate;
    }

    public void setReturnDate(String returnDate) {
        this.returnDate = returnDate;
    }

    public String getContactEmail() {
        return contactEmail;
    }

    public void setContactEmail(String contactEmail) {
        this.contactEmail = contactEmail;
    }

    public String getSeatPreference() {
        return seatPreference;
    }

    public void setSeatPreference(String seatPreference) {
        this.seatPreference = seatPreference;
    }

    public TripStatus getStatus() {
        return status;
    }

    public void setStatus(TripStatus status) {
        this.status = status;
    }

    public FlightReservation getFlight() {
        return flight;
    }

    public void setFlight(FlightReservation flight) {
        this.flight = flight;
    }

    public HotelReservation getHotel() {
        return hotel;
    }

    public void setHotel(HotelReservation hotel) {
        this.hotel = hotel;
    }

    public int getTotalPrice() {
        return totalPrice;
    }

    public void setTotalPrice(int totalPrice) {
        this.totalPrice = totalPrice;
    }

    public String getPaymentReference() {
        return paymentReference;
    }

    public void setPaymentReference(String paymentReference) {
        this.paymentReference = paymentReference;
    }

    public String getCancelReason() {
        return cancelReason;
    }

    public void setCancelReason(String cancelReason) {
        this.cancelReason = cancelReason;
    }

    public boolean isFlightCancelled() {
        return flightCancelled;
    }

    public void setFlightCancelled(boolean flightCancelled) {
        this.flightCancelled = flightCancelled;
    }

    public boolean isHotelReleased() {
        return hotelReleased;
    }

    public void setHotelReleased(boolean hotelReleased) {
        this.hotelReleased = hotelReleased;
    }

    public boolean isRefunded() {
        return refunded;
    }

    public void setRefunded(boolean refunded) {
        this.refunded = refunded;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(long createdAt) {
        this.createdAt = createdAt;
    }

    public long getClosedAt() {
        return closedAt;
    }

    public void setClosedAt(long closedAt) {
        this.closedAt = closedAt;
    }
}
