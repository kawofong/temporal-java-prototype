// Fleet monitoring workflow implementation. A linear detection-to-actioning pipeline that mirrors
// the fleet spec: query the battery database, run the telemetry signature query, then open a service
// ticket and raise an alarm on the (flaky) service desk. Progress is observable via the getStatus
// query; the flaky service-desk steps rely on the default Activity retry policy to reach success.
package io.temporal.prototype.fleet;

import io.temporal.prototype.fleet.models.Alarm;
import io.temporal.prototype.fleet.models.BatterySite;
import io.temporal.prototype.fleet.models.FleetAnalysisRequest;
import io.temporal.prototype.fleet.models.FleetAnalysisState;
import io.temporal.prototype.fleet.models.FleetAnalysisStatus;
import io.temporal.prototype.fleet.models.ServiceTicket;
import io.temporal.prototype.fleet.models.TelemetryResult;
import io.temporal.activity.ActivityOptions;
import io.temporal.spring.boot.WorkflowImpl;
import io.temporal.workflow.Workflow;
import io.temporal.workflow.WorkflowInit;
import java.time.Duration;
import java.util.List;

@WorkflowImpl(taskQueues = TaskQueues.FLEET_TASK_QUEUE)
public class FleetAnalysisWorkflowImpl implements FleetAnalysisWorkflow {

    private FleetAnalysisState state;

    // Reasonable start-to-close timeout; retries use the default policy (spec §7), which retries the
    // flaky service-desk activities until they succeed.
    private final FleetActivities activities = Workflow.newActivityStub(
        FleetActivities.class,
        ActivityOptions.newBuilder()
            .setStartToCloseTimeout(Duration.ofSeconds(30))
            .build());

    @WorkflowInit
    public FleetAnalysisWorkflowImpl(FleetAnalysisRequest request) {
        this.state = FleetAnalysisState.fromRequest(request);
    }

    @Override
    public FleetAnalysisState analyzeFleet(FleetAnalysisRequest request) {
        state.setCreatedAt(Workflow.currentTimeMillis());

        // ── 1. Query battery site records (battery database) ──────────────────────────────
        state.setStatus(FleetAnalysisStatus.QUERYING_SITES);
        List<BatterySite> sites = activities.queryBatterySites(request.region());
        state.setSites(sites);

        // ── 2. Execute the telemetry signature query (telemetry store) ────────────────────
        state.setStatus(FleetAnalysisStatus.EXECUTING_TELEMETRY);
        TelemetryResult telemetry = activities.executeTelemetryQuery(request.region(), sites);
        state.setTelemetry(telemetry);

        // ── 3. Create a service ticket (service desk — flaky, default retries) ────────────
        state.setStatus(FleetAnalysisStatus.CREATING_TICKET);
        ServiceTicket ticket = activities.createServiceTicket(
            request.region(), telemetry.failingDeviceCount());
        state.setTicket(ticket);

        // ── 4. Create an alarm (service desk — flaky, default retries) ────────────────────
        state.setStatus(FleetAnalysisStatus.CREATING_ALARM);
        Alarm alarm = activities.createAlarm(ticket.ticketId(), telemetry.failingDeviceCount());
        state.setAlarm(alarm);

        state.setStatus(FleetAnalysisStatus.COMPLETED);
        state.setClosedAt(Workflow.currentTimeMillis());
        return state;
    }

    @Override
    public FleetAnalysisState getStatus() {
        return state;
    }
}
