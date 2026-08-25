// Tests the RuleService WorkflowClient facade against an in-process TestWorkflowEnvironment:
// create, query, the field edits, delete, idempotent re-start, the forceContinueAsNew signal, and
// the API-level copy. The list flow is not covered here (TestWorkflowEnvironment has no
// ListWorkflowExecutions).
package io.temporal.prototype.api;

import static org.assertj.core.api.Assertions.assertThat;

import io.temporal.api.enums.v1.IndexedValueType;
import io.temporal.client.WorkflowTargetOptions;
import io.temporal.prototype.rule.RuleActivitiesImpl;
import io.temporal.prototype.rule.RuleSearchAttributes;
import io.temporal.prototype.rule.RuleWorkflowId;
import io.temporal.prototype.rule.RuleWorkflowImpl;
import io.temporal.prototype.rule.TaskQueues;
import io.temporal.prototype.rule.models.FieldUpdate;
import io.temporal.prototype.rule.models.RuleState;
import io.temporal.prototype.rule.models.RuleStatus;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RuleServiceTest {

    private TestWorkflowEnvironment env;
    private RuleService service;

    @BeforeEach
    void setUp() {
        env = TestWorkflowEnvironment.newInstance();
        env.registerSearchAttribute(
            RuleSearchAttributes.RULE_STATUS_NAME, IndexedValueType.INDEXED_VALUE_TYPE_KEYWORD);

        Worker worker = env.newWorker(TaskQueues.RULE_TASK_QUEUE);
        worker.registerWorkflowImplementationTypes(RuleWorkflowImpl.class);
        worker.registerActivitiesImplementations(new RuleActivitiesImpl());

        env.start();
        service = new RuleService(env.getWorkflowClient());
    }

    @AfterEach
    void tearDown() {
        env.close();
    }

    private StartRuleRequest request(String ruleId) {
        return new StartRuleRequest(ruleId, "temperature > 100", "raise alarm", "overheating guard");
    }

    @Test
    void startCreatesRuleQueryableAtV1() {
        String ruleId = UUID.randomUUID().toString();
        StartRuleResponse response = service.start(request(ruleId));
        assertThat(response.ruleId()).isEqualTo(ruleId);

        RuleState state = service.getRule(ruleId);
        assertThat(state.getStatus()).isEqualTo(RuleStatus.ACTIVE);
        assertThat(state.getVersion()).isEqualTo("v1");
        assertThat(state.getCondition()).isEqualTo("temperature > 100");
    }

    @Test
    void startGeneratesRuleIdWhenBlank() {
        StartRuleResponse response = service.start(
            new StartRuleRequest(null, "c", "q", "d"));
        assertThat(response.ruleId()).isNotBlank();
        assertThat(service.getRule(response.ruleId()).getStatus()).isEqualTo(RuleStatus.ACTIVE);
    }

    @Test
    void startIsIdempotentForTheSameRuleId() {
        String ruleId = UUID.randomUUID().toString();
        service.start(request(ruleId));

        StartRuleResponse again = service.start(request(ruleId));
        assertThat(again.ruleId()).isEqualTo(ruleId);
        assertThat(again.message()).contains("already exists");
    }

    @Test
    void editsBumpVersionThroughTheFacade() {
        String ruleId = UUID.randomUUID().toString();
        service.start(request(ruleId));

        RuleState afterCondition = service.updateCondition(ruleId, new FieldUpdate("temperature > 120"));
        assertThat(afterCondition.getVersion()).isEqualTo("v2");
        assertThat(afterCondition.getCondition()).isEqualTo("temperature > 120");

        RuleState afterConsequence = service.updateConsequence(ruleId, new FieldUpdate("page on-call"));
        assertThat(afterConsequence.getVersion()).isEqualTo("v3");

        RuleState afterDescription = service.updateDescription(ruleId, new FieldUpdate(""));
        assertThat(afterDescription.getVersion()).isEqualTo("v4");
        assertThat(afterDescription.getDescription()).isEmpty();
    }

    @Test
    void deleteSetsInactive() {
        String ruleId = UUID.randomUUID().toString();
        service.start(request(ruleId));

        RuleState deleted = service.deleteRule(ruleId);
        assertThat(deleted.getStatus()).isEqualTo(RuleStatus.INACTIVE);
    }

    // Run id of the rule's current run — it changes exactly when the entity continues-as-new.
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
    void forceContinueAsNewRollsTheRunAndKeepsTheRuleUsable() {
        String ruleId = UUID.randomUUID().toString();
        service.start(request(ruleId));
        service.updateCondition(ruleId, new FieldUpdate("temperature > 120"));
        String firstRunId = currentRunId(ruleId);

        service.forceContinueAsNew(ruleId);
        env.sleep(Duration.ofSeconds(1));

        assertThat(currentRunId(ruleId)).isNotEqualTo(firstRunId);
        // The facade keeps addressing the rule by id, so it lands on the new run transparently.
        assertThat(service.getRule(ruleId).getVersion()).isEqualTo("v2");
        assertThat(service.updateConsequence(ruleId, new FieldUpdate("page on-call")).getVersion())
            .isEqualTo("v3");
    }

    @Test
    void copyClonesFieldsIntoANewRule() {
        String ruleId = UUID.randomUUID().toString();
        service.start(request(ruleId));
        service.updateCondition(ruleId, new FieldUpdate("temperature > 200"));

        StartRuleResponse copy = service.copy(ruleId);
        assertThat(copy.ruleId()).isNotEqualTo(ruleId);

        RuleState copied = service.getRule(copy.ruleId());
        assertThat(copied.getCondition()).isEqualTo("temperature > 200");
        assertThat(copied.getConsequence()).isEqualTo("raise alarm");
        assertThat(copied.getVersion()).isEqualTo("v1");
        assertThat(copied.getStatus()).isEqualTo(RuleStatus.ACTIVE);
    }
}
