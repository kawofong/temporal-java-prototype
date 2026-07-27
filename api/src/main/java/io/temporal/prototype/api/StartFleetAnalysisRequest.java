// Request body to start a fleet analysis run. The region scopes the battery-database and telemetry
// queries. Normally the workflow is started by a daily Temporal schedule; this endpoint lets the app
// start an ad-hoc run.
package io.temporal.prototype.api;

public record StartFleetAnalysisRequest(String region) {
}
