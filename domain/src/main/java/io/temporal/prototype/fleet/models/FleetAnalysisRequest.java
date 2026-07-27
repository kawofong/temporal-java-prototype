// Input to FleetAnalysisWorkflow: which fleet region's battery devices to analyze. Started daily by
// a Temporal schedule; the region scopes the battery-database and telemetry queries.
package io.temporal.prototype.fleet.models;

public record FleetAnalysisRequest(String region) {
}
