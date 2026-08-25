// Service layer that facades Temporal WorkflowClient interactions for the rule entity workflow.
// The caller supplies the ruleId (the workflow id suffix); a retried start with the same ruleId
// dedupes onto the existing run. Copy is API-level (query source + start a new run), not a workflow.
package io.temporal.prototype.api;

import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowExecutionAlreadyStarted;
import io.temporal.client.WorkflowOptions;
import io.temporal.prototype.rule.RuleVisibilityQuery;
import io.temporal.prototype.rule.RuleWorkflow;
import io.temporal.prototype.rule.RuleWorkflowId;
import io.temporal.prototype.rule.TaskQueues;
import io.temporal.prototype.rule.models.FieldUpdate;
import io.temporal.prototype.rule.models.RuleDefinition;
import io.temporal.prototype.rule.models.RuleState;
import io.temporal.prototype.rule.models.RuleStatus;
import io.temporal.prototype.rule.models.RuleSummary;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

@Service
public class RuleService {

    private static final String TASK_QUEUE = TaskQueues.RULE_TASK_QUEUE;

    private final WorkflowClient workflowClient;

    public RuleService(WorkflowClient workflowClient) {
        this.workflowClient = workflowClient;
    }

    private RuleWorkflow stub(String ruleId) {
        return workflowClient.newWorkflowStub(RuleWorkflow.class, RuleWorkflowId.of(ruleId));
    }

    // Creates a rule. Blank condition/consequence/ruleId are NOT rejected here on purpose: malformed
    // input is caught by the workflow's in-workflow validation, which surfaces on GET (see spec §8).
    // A duplicate start (same ruleId, run still open) dedupes onto the existing run.
    public StartRuleResponse start(StartRuleRequest req) {
        String ruleId = hasText(req.ruleId()) ? req.ruleId() : UUID.randomUUID().toString();
        RuleDefinition definition = new RuleDefinition(
            ruleId, req.condition(), req.consequence(), req.description());

        RuleWorkflow wf = workflowClient.newWorkflowStub(
            RuleWorkflow.class,
            WorkflowOptions.newBuilder()
                .setTaskQueue(TASK_QUEUE)
                .setWorkflowId(RuleWorkflowId.of(ruleId))
                .build());
        try {
            WorkflowClient.start(wf::runRule, RuleState.forCreate(definition));
        } catch (WorkflowExecutionAlreadyStarted alreadyStarted) {
            // Idempotent start: the run already exists, so return its id rather than erroring.
            return new StartRuleResponse(ruleId, "Rule already exists.");
        }
        return new StartRuleResponse(
            ruleId, "Rule created. Query GET /api/v1/rules/" + ruleId + " for its state.");
    }

    public RuleState getRule(String ruleId) {
        return stub(ruleId).getRule();
    }

    // Updates block until their own re-sync commits; the returned state carries the new version.
    public RuleState updateCondition(String ruleId, FieldUpdate update) {
        return stub(ruleId).updateCondition(update);
    }

    public RuleState updateConsequence(String ruleId, FieldUpdate update) {
        return stub(ruleId).updateConsequence(update);
    }

    public RuleState updateDescription(String ruleId, FieldUpdate update) {
        return stub(ruleId).updateDescription(update);
    }

    public RuleState deleteRule(String ruleId) {
        return stub(ruleId).deleteRule();
    }

    // Signal: roll the entity onto a fresh run (e.g. to move it onto a newer workflow build). The
    // stub above is keyed on the workflow id only, so every later call follows the rule across the
    // roll without the caller knowing a new run exists.
    public void forceContinueAsNew(String ruleId) {
        stub(ruleId).forceContinueAsNew();
    }

    // Visibility list. Recovers each ruleId from the workflow id and reads the ruleStatus attribute.
    // Not exercisable on TestWorkflowEnvironment (no ListWorkflowExecutions) — verified on a dev server.
    public List<RuleSummary> list(RuleStatus status) {
        return workflowClient.listExecutions(RuleVisibilityQuery.forStatus(status))
            .map(execution -> new RuleSummary(
                RuleWorkflowId.ruleIdOf(execution.getExecution().getWorkflowId()),
                statusOf(execution.getTypedSearchAttributes())))
            .collect(Collectors.toList());
    }

    // Copy Rule (API-level, not a workflow): query the source, mint a new uuid, and start a second
    // run with the same fields at v1 / ACTIVE. Not durable between the two calls — if the start fails
    // nothing retries it. Works against a deleted source too, since the run stays queryable.
    public StartRuleResponse copy(String sourceRuleId) {
        RuleState source = getRule(sourceRuleId);
        return start(new StartRuleRequest(
            UUID.randomUUID().toString(),
            source.getCondition(),
            source.getConsequence(),
            source.getDescription()));
    }

    private static RuleStatus statusOf(io.temporal.common.SearchAttributes attributes) {
        String value = attributes.get(
            io.temporal.prototype.rule.RuleSearchAttributes.RULE_STATUS);
        return value == null ? null : RuleStatus.valueOf(value);
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
