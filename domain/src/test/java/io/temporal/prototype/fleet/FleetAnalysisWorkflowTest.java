// Unit tests for FleetAnalysisWorkflow on the in-process TestWorkflowEnvironment.
// Covers the happy path (query sites -> telemetry -> ticket -> alarm -> COMPLETED, driven through
// the flaky service desk which the default retry policy retries to success) and the getStatus query.
package io.temporal.prototype.fleet;

import static org.assertj.core.api.Assertions.assertThat;

import io.temporal.prototype.fleet.models.FleetAnalysisRequest;
import io.temporal.prototype.fleet.models.FleetAnalysisState;
import io.temporal.prototype.fleet.models.FleetAnalysisStatus;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import io.temporal.client.WorkflowStub;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class FleetAnalysisWorkflowTest {

    private TestWorkflowEnvironment env;

    @BeforeEach
    void setUp() {
        env = TestWorkflowEnvironment.newInstance();

        Worker fleet = env.newWorker(TaskQueues.FLEET_TASK_QUEUE);
        fleet.registerWorkflowImplementationTypes(FleetAnalysisWorkflowImpl.class);
        fleet.registerActivitiesImplementations(new FleetActivitiesImpl());

        env.start();
    }

    @AfterEach
    void tearDown() {
        env.close();
    }

    private FleetAnalysisWorkflow start(String id, FleetAnalysisRequest request) {
        FleetAnalysisWorkflow wf = env.getWorkflowClient().newWorkflowStub(
            FleetAnalysisWorkflow.class,
            WorkflowOptions.newBuilder()
                .setTaskQueue(TaskQueues.FLEET_TASK_QUEUE)
                .setWorkflowId("fleet-analysis/" + id)
                .build());
        WorkflowClient.start(wf::analyzeFleet, request);
        return wf;
    }

    @Test
    void happyPathQueriesDetectsAndActions() {
        FleetAnalysisWorkflow wf = start("test-happy", new FleetAnalysisRequest("us-west"));

        // The service desk is flaky; the time-skipping server fast-forwards the retry backoff so the
        // workflow drives all four steps to completion.
        FleetAnalysisState done = WorkflowStub.fromTyped(wf).getResult(FleetAnalysisState.class);

        assertThat(done.getStatus()).isEqualTo(FleetAnalysisStatus.COMPLETED);
        assertThat(done.getRegion()).isEqualTo("us-west");
        assertThat(done.getSites()).isNotEmpty();
        assertThat(done.getTelemetry()).isNotNull();
        assertThat(done.getTelemetry().failingDeviceCount()).isGreaterThan(0);
        assertThat(done.getTicket()).isNotNull();
        assertThat(done.getTicket().ticketId()).startsWith("ticket-");
        assertThat(done.getAlarm()).isNotNull();
        assertThat(done.getAlarm().alarmId()).startsWith("alarm-");
        assertThat(done.getClosedAt()).isGreaterThan(0);
    }

    @Test
    void getStatusReturnsFleetAnalysisStatus() {
        FleetAnalysisWorkflow wf = start("test-query", new FleetAnalysisRequest("eu-central"));

        // The workflow runs to completion; the query then reflects the terminal status.
        WorkflowStub.fromTyped(wf).getResult(FleetAnalysisState.class);

        FleetAnalysisState state = wf.getStatus();
        assertThat(state.getStatus()).isEqualTo(FleetAnalysisStatus.COMPLETED);
        assertThat(state.getRegion()).isEqualTo("eu-central");
    }
}
