// Tests the FleetService WorkflowClient facade against an in-process TestWorkflowEnvironment:
// starting an analysis, querying its status, and input validation.
package io.temporal.prototype.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.temporal.prototype.fleet.FleetActivitiesImpl;
import io.temporal.prototype.fleet.FleetAnalysisWorkflow;
import io.temporal.prototype.fleet.FleetAnalysisWorkflowImpl;
import io.temporal.prototype.fleet.TaskQueues;
import io.temporal.prototype.fleet.models.FleetAnalysisState;
import io.temporal.prototype.fleet.models.FleetAnalysisStatus;
import io.temporal.client.WorkflowStub;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class FleetServiceTest {

    private TestWorkflowEnvironment env;
    private FleetService service;

    @BeforeEach
    void setUp() {
        env = TestWorkflowEnvironment.newInstance();

        Worker fleet = env.newWorker(TaskQueues.FLEET_TASK_QUEUE);
        fleet.registerWorkflowImplementationTypes(FleetAnalysisWorkflowImpl.class);
        fleet.registerActivitiesImplementations(new FleetActivitiesImpl());

        env.start();
        service = new FleetService(env.getWorkflowClient());
    }

    @AfterEach
    void tearDown() {
        env.close();
    }

    @Test
    void startDrivesAnalysisToCompleted() {
        StartFleetAnalysisResponse response = service.start(new StartFleetAnalysisRequest("us-west"));
        assertThat(response.analysisId()).isNotBlank();

        assertThat(service.getStatus(response.analysisId()).getRegion()).isEqualTo("us-west");

        FleetAnalysisWorkflow wf = env.getWorkflowClient().newWorkflowStub(
            FleetAnalysisWorkflow.class, FleetService.workflowId(response.analysisId()));
        FleetAnalysisState done = WorkflowStub.fromTyped(wf).getResult(FleetAnalysisState.class);
        assertThat(done.getStatus()).isEqualTo(FleetAnalysisStatus.COMPLETED);
        assertThat(done.getTicket().ticketId()).startsWith("ticket-");
        assertThat(done.getAlarm().alarmId()).startsWith("alarm-");
    }

    @Test
    void startRejectsBlankRegion() {
        assertThatThrownBy(() -> service.start(new StartFleetAnalysisRequest("")))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.start(new StartFleetAnalysisRequest(null)))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
