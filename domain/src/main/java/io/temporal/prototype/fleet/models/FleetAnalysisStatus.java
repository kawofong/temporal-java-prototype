// Lifecycle status of a fleet analysis run, returned by the getStatus query so callers can see
// which detection-to-actioning step the workflow has completed.
package io.temporal.prototype.fleet.models;

public enum FleetAnalysisStatus {
    // Querying the battery database for the region's site records (sequential activity).
    QUERYING_SITES,
    // Running the signature telemetry query against the telemetry store to detect failures.
    EXECUTING_TELEMETRY,
    // Opening a service ticket on the (flaky) service desk for the detected failures.
    CREATING_TICKET,
    // Raising an alarm on the (flaky) service desk against the ticket.
    CREATING_ALARM,
    // All steps completed successfully; the analysis is done.
    COMPLETED
}
