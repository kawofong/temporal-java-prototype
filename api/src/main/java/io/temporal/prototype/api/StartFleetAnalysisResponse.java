// Response returned when a fleet analysis is started: the generated analysis id (also the workflow
// id suffix, used as the path id for subsequent calls) and a short message.
package io.temporal.prototype.api;

public record StartFleetAnalysisResponse(String analysisId, String message) {
}
