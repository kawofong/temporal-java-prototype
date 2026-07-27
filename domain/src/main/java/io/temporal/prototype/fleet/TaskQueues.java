// Task-queue name constant owned by the fleet domain.
// Each domain owns its own queue names, so no domain reaches into another's constants.
package io.temporal.prototype.fleet;

public final class TaskQueues {

    // Hosts FleetAnalysisWorkflow and its activities (query sites, telemetry query, ticket, alarm).
    public static final String FLEET_TASK_QUEUE = "fleet-task-queue";

    private TaskQueues() {
    }
}
