// Service layer that facades Temporal WorkflowClient interactions for the fleet analysis workflow.
// The analysis id is generated here, before the workflow starts, and used as the workflow id suffix
// (business key fleet-analysis/{id}) so retries and idempotent starts dedupe onto one run.
package io.temporal.prototype.api;

import io.temporal.prototype.fleet.FleetAnalysisWorkflow;
import io.temporal.prototype.fleet.TaskQueues;
import io.temporal.prototype.fleet.models.FleetAnalysisRequest;
import io.temporal.prototype.fleet.models.FleetAnalysisState;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class FleetService {

    private static final String TASK_QUEUE = TaskQueues.FLEET_TASK_QUEUE;
    private static final String WORKFLOW_ID_PREFIX = "fleet-analysis/";

    private final WorkflowClient workflowClient;

    public FleetService(WorkflowClient workflowClient) {
        this.workflowClient = workflowClient;
    }

    public static String workflowId(String analysisId) {
        return WORKFLOW_ID_PREFIX + analysisId;
    }

    private static String generateAnalysisId() {
        return UUID.randomUUID().toString();
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    public StartFleetAnalysisResponse start(StartFleetAnalysisRequest req) {
        if (!hasText(req.region())) {
            throw new IllegalArgumentException("region is required");
        }

        String analysisId = generateAnalysisId();
        FleetAnalysisRequest input = new FleetAnalysisRequest(req.region());

        FleetAnalysisWorkflow wf = workflowClient.newWorkflowStub(
            FleetAnalysisWorkflow.class,
            WorkflowOptions.newBuilder()
                .setTaskQueue(TASK_QUEUE)
                .setWorkflowId(workflowId(analysisId))
                .build());
        WorkflowClient.start(wf::analyzeFleet, input);

        return new StartFleetAnalysisResponse(
            analysisId,
            "Fleet analysis started. Poll GET /api/v1/fleet/" + analysisId + " for progress.");
    }

    // Query: the fleet analysis status, so callers can see which step has completed.
    public FleetAnalysisState getStatus(String analysisId) {
        return workflowClient.newWorkflowStub(FleetAnalysisWorkflow.class, workflowId(analysisId))
            .getStatus();
    }
}
