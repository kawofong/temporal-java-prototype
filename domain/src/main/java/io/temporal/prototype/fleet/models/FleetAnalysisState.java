// Mutable state of a fleet analysis run, returned by the getStatus query so callers can observe
// progress: the region, which step completed (status), the battery sites found, the telemetry
// result, and the ticket + alarm created. A plain mutable POJO so Temporal's default Jackson
// converter round-trips it.
package io.temporal.prototype.fleet.models;

import java.util.List;

public class FleetAnalysisState {

    private String region;
    private FleetAnalysisStatus status;
    private List<BatterySite> sites;
    private TelemetryResult telemetry;
    private ServiceTicket ticket;
    private Alarm alarm;

    private long createdAt;
    private long closedAt;

    public FleetAnalysisState() {
    }

    // Builds the initial state from the request. Used by @WorkflowInit so an early query (before the
    // first workflow task) already sees a well-formed state.
    public static FleetAnalysisState fromRequest(FleetAnalysisRequest request) {
        FleetAnalysisState state = new FleetAnalysisState();
        state.region = request.region();
        state.status = FleetAnalysisStatus.QUERYING_SITES;
        return state;
    }

    public String getRegion() {
        return region;
    }

    public void setRegion(String region) {
        this.region = region;
    }

    public FleetAnalysisStatus getStatus() {
        return status;
    }

    public void setStatus(FleetAnalysisStatus status) {
        this.status = status;
    }

    public List<BatterySite> getSites() {
        return sites;
    }

    public void setSites(List<BatterySite> sites) {
        this.sites = sites;
    }

    public TelemetryResult getTelemetry() {
        return telemetry;
    }

    public void setTelemetry(TelemetryResult telemetry) {
        this.telemetry = telemetry;
    }

    public ServiceTicket getTicket() {
        return ticket;
    }

    public void setTicket(ServiceTicket ticket) {
        this.ticket = ticket;
    }

    public Alarm getAlarm() {
        return alarm;
    }

    public void setAlarm(Alarm alarm) {
        this.alarm = alarm;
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
