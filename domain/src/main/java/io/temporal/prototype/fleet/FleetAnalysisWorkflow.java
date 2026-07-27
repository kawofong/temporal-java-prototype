// Workflow interface for the fleet monitoring detection-to-actioning pipeline: query battery sites,
// run the telemetry signature query, then open a service ticket and raise an alarm on the service
// desk. Started daily by a Temporal schedule; exposes progress via the getStatus query.
package io.temporal.prototype.fleet;

import io.temporal.prototype.fleet.models.FleetAnalysisRequest;
import io.temporal.prototype.fleet.models.FleetAnalysisState;
import io.temporal.workflow.QueryMethod;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

@WorkflowInterface
public interface FleetAnalysisWorkflow {

    @WorkflowMethod
    FleetAnalysisState analyzeFleet(FleetAnalysisRequest request);

    // Query: the fleet analysis status, so callers can see which step has completed.
    @QueryMethod
    FleetAnalysisState getStatus();
}
