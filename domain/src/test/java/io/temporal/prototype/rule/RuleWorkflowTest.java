// Unit tests for RuleWorkflow on the in-process TestWorkflowEnvironment. Covers create (initial v1
// sync + query), the three field edits (version bumps, blank rules), delete (INACTIVE + run
// completes), and validator rejections. The flaky writes are driven to success by the default retry
// policy; the time-skipping server fast-forwards their backoff.
package io.temporal.prototype.rule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.temporal.api.enums.v1.IndexedValueType;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowException;
import io.temporal.client.WorkflowOptions;
import io.temporal.client.WorkflowStub;
import io.temporal.client.WorkflowUpdateException;
import io.temporal.prototype.rule.models.FieldUpdate;
import io.temporal.prototype.rule.models.RuleDefinition;
import io.temporal.prototype.rule.models.RuleState;
import io.temporal.prototype.rule.models.RuleStatus;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RuleWorkflowTest {

    private TestWorkflowEnvironment env;

    @BeforeEach
    void setUp() {
        env = TestWorkflowEnvironment.newInstance();
        env.registerSearchAttribute(
            RuleSearchAttributes.RULE_STATUS_NAME, IndexedValueType.INDEXED_VALUE_TYPE_KEYWORD);

        Worker worker = env.newWorker(TaskQueues.RULE_TASK_QUEUE);
        worker.registerWorkflowImplementationTypes(RuleWorkflowImpl.class);
        worker.registerActivitiesImplementations(new RuleActivitiesImpl());

        env.start();
    }

    @AfterEach
    void tearDown() {
        env.close();
    }

    private RuleDefinition definition(String ruleId) {
        return new RuleDefinition(ruleId, "temperature > 100", "raise alarm", "overheating guard");
    }

    private RuleWorkflow start(String ruleId) {
        RuleWorkflow wf = env.getWorkflowClient().newWorkflowStub(
            RuleWorkflow.class,
            WorkflowOptions.newBuilder()
                .setTaskQueue(TaskQueues.RULE_TASK_QUEUE)
                .setWorkflowId(RuleWorkflowId.of(ruleId))
                .build());
        WorkflowClient.start(wf::runRule, RuleState.forCreate(definition(ruleId)));
        return wf;
    }

    @Test
    void createStartsAtV1Active() {
        RuleWorkflow wf = start(UUID.randomUUID().toString());

        RuleState state = wf.getRule();
        assertThat(state.getStatus()).isEqualTo(RuleStatus.ACTIVE);
        assertThat(state.getVersion()).isEqualTo("v1");
        assertThat(state.getCondition()).isEqualTo("temperature > 100");
        assertThat(state.getConsequence()).isEqualTo("raise alarm");
        assertThat(state.getPendingCommands()).isEqualTo(0);
    }

    @Test
    void editsBumpVersionAndReturnPostSyncState() {
        RuleWorkflow wf = start(UUID.randomUUID().toString());

        RuleState afterCondition = wf.updateCondition(new FieldUpdate("temperature > 120"));
        assertThat(afterCondition.getCondition()).isEqualTo("temperature > 120");
        assertThat(afterCondition.getVersion()).isEqualTo("v2");
        assertThat(afterCondition.getStatus()).isEqualTo(RuleStatus.ACTIVE);
        assertThat(afterCondition.getPendingCommands()).isEqualTo(0);

        RuleState afterConsequence = wf.updateConsequence(new FieldUpdate("page on-call"));
        assertThat(afterConsequence.getConsequence()).isEqualTo("page on-call");
        assertThat(afterConsequence.getVersion()).isEqualTo("v3");
    }

    @Test
    void updateDescriptionAllowsBlankToClearIt() {
        RuleWorkflow wf = start(UUID.randomUUID().toString());

        RuleState cleared = wf.updateDescription(new FieldUpdate(""));
        assertThat(cleared.getDescription()).isEmpty();
        assertThat(cleared.getVersion()).isEqualTo("v2");
    }

    @Test
    void blankConditionAndConsequenceAreRejected() {
        RuleWorkflow wf = start(UUID.randomUUID().toString());

        assertThatThrownBy(() -> wf.updateCondition(new FieldUpdate("   ")))
            .isInstanceOf(WorkflowUpdateException.class);
        assertThatThrownBy(() -> wf.updateConsequence(new FieldUpdate(null)))
            .isInstanceOf(WorkflowUpdateException.class);

        // The rejected edits changed nothing: still v1 with the original values.
        RuleState state = wf.getRule();
        assertThat(state.getVersion()).isEqualTo("v1");
        assertThat(state.getCondition()).isEqualTo("temperature > 100");
    }

    @Test
    void deleteSetsInactiveAndCompletesTheRun() {
        RuleWorkflow wf = start(UUID.randomUUID().toString());
        wf.updateCondition(new FieldUpdate("temperature > 120"));

        RuleState deleted = wf.deleteRule();
        assertThat(deleted.getStatus()).isEqualTo(RuleStatus.INACTIVE);
        assertThat(deleted.getVersion()).isEqualTo("v3"); // v1 create, v2 edit, v3 delete

        // The @WorkflowMethod returns the final state once the run completes.
        RuleState finalState = WorkflowStub.fromTyped(wf).getResult(RuleState.class);
        assertThat(finalState.getStatus()).isEqualTo(RuleStatus.INACTIVE);
    }

    @Test
    void editsAreRejectedOnceTheRuleIsDeleted() {
        RuleWorkflow wf = start(UUID.randomUUID().toString());
        wf.deleteRule();

        // The run has completed, so no further edit (or a second delete) is accepted.
        assertThatThrownBy(() -> wf.updateCondition(new FieldUpdate("temperature > 130")))
            .isInstanceOf(WorkflowException.class);
        assertThatThrownBy(wf::deleteRule)
            .isInstanceOf(WorkflowException.class);
    }

    @Test
    void invalidRuleIdFailsValidationBeforeAnyWrite() {
        RuleWorkflow wf = env.getWorkflowClient().newWorkflowStub(
            RuleWorkflow.class,
            WorkflowOptions.newBuilder()
                .setTaskQueue(TaskQueues.RULE_TASK_QUEUE)
                .setWorkflowId(RuleWorkflowId.of("not-a-uuid"))
                .build());
        WorkflowClient.start(
            wf::runRule,
            RuleState.forCreate(new RuleDefinition("not-a-uuid", "c", "q", "d")));

        // In-workflow validation fails the run non-retryably on its first task.
        assertThatThrownBy(() -> WorkflowStub.fromTyped(wf).getResult(RuleState.class))
            .isInstanceOf(WorkflowException.class);
    }

    @Test
    void blankConditionOnCreateFailsValidation() {
        String ruleId = UUID.randomUUID().toString();
        RuleWorkflow wf = env.getWorkflowClient().newWorkflowStub(
            RuleWorkflow.class,
            WorkflowOptions.newBuilder()
                .setTaskQueue(TaskQueues.RULE_TASK_QUEUE)
                .setWorkflowId(RuleWorkflowId.of(ruleId))
                .build());
        WorkflowClient.start(
            wf::runRule,
            RuleState.forCreate(new RuleDefinition(ruleId, "  ", "raise alarm", null)));

        assertThatThrownBy(() -> WorkflowStub.fromTyped(wf).getResult(RuleState.class))
            .isInstanceOf(WorkflowException.class);
    }
}
