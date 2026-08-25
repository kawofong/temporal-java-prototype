// Unit tests for RuleWorkflow on the in-process TestWorkflowEnvironment. Covers create (initial v1
// sync + query), the three field edits (version bumps, blank rules), delete (INACTIVE + run
// completes), validator rejections, and both continue-as-new triggers (the weekly timer and the
// forceContinueAsNew signal). The flaky writes are driven to success by the default retry policy;
// the time-skipping server fast-forwards their backoff.
package io.temporal.prototype.rule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.temporal.api.enums.v1.IndexedValueType;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowException;
import io.temporal.client.WorkflowOptions;
import io.temporal.client.WorkflowStub;
import io.temporal.client.WorkflowTargetOptions;
import io.temporal.client.WorkflowUpdateException;
import io.temporal.prototype.rule.models.FieldUpdate;
import io.temporal.prototype.rule.models.RuleDefinition;
import io.temporal.prototype.rule.models.RuleState;
import io.temporal.prototype.rule.models.RuleStatus;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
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

    // A stub keyed on the workflow id only, so it follows the entity across continue-as-new (the
    // start stub above is pinned to the run it started). This is how RuleService addresses the rule.
    private RuleWorkflow entity(String ruleId) {
        return env.getWorkflowClient().newWorkflowStub(RuleWorkflow.class, RuleWorkflowId.of(ruleId));
    }

    // Run id of the entity's CURRENT run — it changes exactly when the run continues-as-new. Targeted
    // by workflow id with no run id, so it always resolves the latest run in the chain.
    private String currentRunId(String ruleId) {
        return env.getWorkflowClient()
            .newUntypedWorkflowStub(WorkflowTargetOptions.newBuilder()
                .setWorkflowId(RuleWorkflowId.of(ruleId))
                .build())
            .describe()
            .getExecution()
            .getRunId();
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
    void theWeeklyTimerRollsTheRunEvenWhenTheRuleIsIdle() {
        String ruleId = UUID.randomUUID().toString();
        start(ruleId);
        String firstRunId = currentRunId(ruleId);

        // Idle for longer than the interval: the timer alone must roll the entity onto a new run.
        env.sleep(RuleWorkflowImpl.CONTINUE_AS_NEW_INTERVAL.plusDays(1));

        assertThat(currentRunId(ruleId)).isNotEqualTo(firstRunId);

        // The new run inherited the state and skipped the initial validate + v1 sync.
        RuleState carried = entity(ruleId).getRule();
        assertThat(carried.getVersion()).isEqualTo("v1");
        assertThat(carried.getStatus()).isEqualTo(RuleStatus.ACTIVE);
        assertThat(carried.getCondition()).isEqualTo("temperature > 100");
    }

    @Test
    void forceContinueAsNewRollsTheRunOnDemand() {
        String ruleId = UUID.randomUUID().toString();
        RuleWorkflow wf = start(ruleId);
        wf.updateCondition(new FieldUpdate("temperature > 120"));
        String firstRunId = currentRunId(ruleId);
        long startedAt = env.currentTimeMillis();

        entity(ruleId).forceContinueAsNew();
        // A second of virtual time is plenty for the signal, and far short of the weekly timer — so
        // this asserts the signal caused the roll, not the interval elapsing.
        env.sleep(Duration.ofSeconds(1));

        assertThat(currentRunId(ruleId)).isNotEqualTo(firstRunId);
        assertThat(env.currentTimeMillis() - startedAt)
            .isLessThan(RuleWorkflowImpl.CONTINUE_AS_NEW_INTERVAL.toMillis());

        // Version and status carry over, and the new run keeps serving edits from there.
        RuleState carried = entity(ruleId).getRule();
        assertThat(carried.getVersion()).isEqualTo("v2");
        assertThat(carried.getCondition()).isEqualTo("temperature > 120");
        assertThat(carried.getStatus()).isEqualTo(RuleStatus.ACTIVE);
        assertThat(entity(ruleId).updateConsequence(new FieldUpdate("page on-call")).getVersion())
            .isEqualTo("v3");
    }

    @Test
    void deleteStillCompletesTheRunAfterAContinueAsNew() {
        String ruleId = UUID.randomUUID().toString();
        start(ruleId);
        entity(ruleId).forceContinueAsNew();
        env.sleep(Duration.ofSeconds(1));

        RuleState deleted = entity(ruleId).deleteRule();
        assertThat(deleted.getStatus()).isEqualTo(RuleStatus.INACTIVE);
        assertThat(deleted.getVersion()).isEqualTo("v2"); // v1 create, v2 delete — the roll adds none
    }

    // Both of the next two tests pin down the same hazard: a handler can only finish once the command
    // loop records its outcome, so anywhere the loop waits for handlers it must not be able to strand
    // one. They send work concurrently to land inside that window, and use bounded waits so a
    // regression fails the run instead of hanging it.

    @Test
    void editsArrivingWhileARollIsPendingStillCommit() throws Exception {
        String ruleId = UUID.randomUUID().toString();
        start(ruleId);

        ExecutorService pool = Executors.newFixedThreadPool(3);
        try {
            entity(ruleId).forceContinueAsNew();

            List<Future<RuleState>> edits = new ArrayList<>();
            for (int i = 0; i < 3; i++) {
                String value = "temperature > " + (110 + i);
                edits.add(pool.submit(() -> entity(ruleId).updateCondition(new FieldUpdate(value))));
            }
            for (Future<RuleState> edit : edits) {
                assertThat(edit.get(60, TimeUnit.SECONDS).getStatus()).isEqualTo(RuleStatus.ACTIVE);
            }
        } finally {
            pool.shutdownNow();
        }

        // v1 create + one bump per edit: no edit was dropped or stranded by the roll.
        assertThat(entity(ruleId).getRule().getVersion()).isEqualTo("v4");
    }

    @Test
    void anEditRacingDeleteSettlesAndTheRunStillCompletes() throws Exception {
        String ruleId = UUID.randomUUID().toString();
        RuleWorkflow wf = start(ruleId);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<RuleState> deleted = pool.submit(() -> entity(ruleId).deleteRule());
            Future<?> edit = pool.submit(() -> {
                try {
                    return entity(ruleId).updateCondition(new FieldUpdate("temperature > 130"));
                } catch (RuntimeException rejected) {
                    // Losing the race is fine — the edit is rejected or fails because the rule is
                    // gone. Being left to wait forever on an outcome nobody will record is not.
                    return rejected;
                }
            });

            assertThat(deleted.get(60, TimeUnit.SECONDS).getStatus()).isEqualTo(RuleStatus.INACTIVE);
            assertThat(edit.get(60, TimeUnit.SECONDS)).isNotNull();
        } finally {
            pool.shutdownNow();
        }

        RuleState finalState =
            WorkflowStub.fromTyped(wf).getResult(60, TimeUnit.SECONDS, RuleState.class);
        assertThat(finalState.getStatus()).isEqualTo(RuleStatus.INACTIVE);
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
