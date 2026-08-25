// Rule entity workflow. One long-lived run per rule holds its state as the source of truth and, on
// every create/edit/delete, re-syncs the rule to two flaky stores (DB + cache) in parallel. Edits
// arrive as updates that enqueue a command and await only their own outcome; a single-command drain
// loop serializes the writes and keeps the version sequence deterministic. Continue-as-new keeps the
// otherwise-unbounded entity history in check.
package io.temporal.prototype.rule;

import io.temporal.activity.ActivityOptions;
import io.temporal.failure.ApplicationFailure;
import io.temporal.failure.TemporalFailure;
import io.temporal.prototype.rule.models.Command;
import io.temporal.prototype.rule.models.CommandOutcome;
import io.temporal.prototype.rule.models.CommandType;
import io.temporal.prototype.rule.models.FieldUpdate;
import io.temporal.prototype.rule.models.RuleState;
import io.temporal.prototype.rule.models.RuleStatus;
import io.temporal.spring.boot.WorkflowImpl;
import io.temporal.workflow.Async;
import io.temporal.workflow.Promise;
import io.temporal.workflow.Workflow;
import io.temporal.workflow.WorkflowInit;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@WorkflowImpl(taskQueues = TaskQueues.RULE_TASK_QUEUE)
public class RuleWorkflowImpl implements RuleWorkflow {

    private final RuleState state;

    // A plain Deque, not a WorkflowQueue: workflow code is single-threaded (handlers interleave only
    // at await points), so this is deterministic, and it gives us isEmpty()/size() for the loop
    // condition and pendingCommands. Updates push here; the main loop drains one at a time.
    private final Deque<Command> queue = new ArrayDeque<>();
    // commandId -> outcome, so each update handler picks up exactly its own command's result.
    private final Map<String, CommandOutcome> outcomes = new HashMap<>();
    // Set once a delete has been accepted, so later edit/delete validators reject.
    private boolean deleteRequested = false;

    // No RetryOptions: the default policy (infinite exponential backoff) drives the flaky stores to
    // success, so a sick store blocks the edit rather than failing it (see the spec's §7 trade-off).
    private final RuleActivities activities = Workflow.newActivityStub(
        RuleActivities.class,
        ActivityOptions.newBuilder()
            .setStartToCloseTimeout(Duration.ofSeconds(10))
            .build());

    @WorkflowInit
    public RuleWorkflowImpl(RuleState initial) {
        // Copy so the caller's argument object is never mutated as the entity evolves.
        this.state = initial.copy();
    }

    @Override
    public RuleState runRule(RuleState initial) {
        // A continued run inherits already-validated, already-synced state; only a fresh start
        // validates and does the initial v1 write.
        boolean freshStart = Workflow.getInfo().getContinuedExecutionRunId().isEmpty();
        if (freshStart) {
            // In-workflow validation (not an activity — it touches no external system). A rejection
            // fails the run on its first workflow task, before any store write.
            validate();
        }
        // Re-establish the search attribute on every run so it survives continue-as-new.
        RuleSearchAttributes.upsertRuleStatus(state.getStatus());
        if (freshStart) {
            syncStores();
        }

        while (true) {
            Workflow.await(() -> !queue.isEmpty() || Workflow.getInfo().isContinueAsNewSuggested());

            // Drain one command at a time so the DB+cache writes serialize and versions stay ordered.
            while (!queue.isEmpty()) {
                Command command = queue.poll();
                CommandOutcome outcome = process(command);
                outcomes.put(command.commandId(), outcome);
                if (outcome.failure() == null && command.type() == CommandType.DELETE) {
                    // Delete committed: wait for any in-flight handler so no queued edit is abandoned,
                    // then end the run and return the final INACTIVE state.
                    Workflow.await(Workflow::isEveryHandlerFinished);
                    return state;
                }
            }

            // Queue drained and history is large: carry current state into a fresh run. Waiting for
            // handlers also guarantees none is still parked on an outcomes entry.
            if (Workflow.getInfo().isContinueAsNewSuggested()) {
                Workflow.await(Workflow::isEveryHandlerFinished);
                Workflow.continueAsNew(state);
            }
        }
    }

    // ── Updates ──────────────────────────────────────────────────────────────────────────────

    @Override
    public RuleState updateCondition(FieldUpdate update) {
        return enqueueAndAwait(CommandType.UPDATE_CONDITION, update.value());
    }

    @Override
    public void validateUpdateCondition(FieldUpdate update) {
        rejectIfDeleting();
        requireNonBlank(update.value(), "condition");
    }

    @Override
    public RuleState updateConsequence(FieldUpdate update) {
        return enqueueAndAwait(CommandType.UPDATE_CONSEQUENCE, update.value());
    }

    @Override
    public void validateUpdateConsequence(FieldUpdate update) {
        rejectIfDeleting();
        requireNonBlank(update.value(), "consequence");
    }

    @Override
    public RuleState updateDescription(FieldUpdate update) {
        return enqueueAndAwait(CommandType.UPDATE_DESCRIPTION, update.value());
    }

    @Override
    public void validateUpdateDescription(FieldUpdate update) {
        // Blank is allowed here — it clears the description — so only the deletion guard applies.
        rejectIfDeleting();
    }

    @Override
    public RuleState deleteRule() {
        return enqueueAndAwait(CommandType.DELETE, null);
    }

    @Override
    public void validateDeleteRule() {
        if (deleteRequested) {
            throw new IllegalArgumentException("rule is already being deleted");
        }
    }

    @Override
    public RuleState getRule() {
        // Read-only: a fresh snapshot carrying the live queue depth; the canonical state is untouched.
        return state.snapshot(queue.size());
    }

    // ── Internals ────────────────────────────────────────────────────────────────────────────

    // Enqueues one command with a deterministic id and blocks until the loop records ITS outcome.
    private RuleState enqueueAndAwait(CommandType type, String value) {
        String commandId = Workflow.randomUUID().toString();
        queue.add(new Command(commandId, type, value));
        if (type == CommandType.DELETE) {
            // Set here (not in the validator, which must stay read-only) so later validators reject.
            deleteRequested = true;
        }
        // Wait only on our own command — not queue.isEmpty() or a shared marker, which would block
        // this handler behind unrelated commands enqueued after it.
        Workflow.await(() -> outcomes.containsKey(commandId));
        CommandOutcome outcome = outcomes.remove(commandId); // remove keeps outcomes bounded
        if (outcome.failure() != null) {
            throw outcome.failure();
        }
        return outcome.state();
    }

    // Applies one command: mutate state, bump the version, re-sync both stores, and return the
    // outcome. A permanent write failure is recorded against this one command only; the loop
    // continues (with infinite retries this branch is effectively unreachable in the prototype).
    private CommandOutcome process(Command command) {
        switch (command.type()) {
            case UPDATE_CONDITION -> state.setCondition(command.value());
            case UPDATE_CONSEQUENCE -> state.setConsequence(command.value());
            case UPDATE_DESCRIPTION -> state.setDescription(command.value());
            case DELETE -> state.setStatus(RuleStatus.INACTIVE);
        }
        bumpVersion();
        try {
            syncStores();
        } catch (TemporalFailure e) {
            return CommandOutcome.failed(
                ApplicationFailure.newNonRetryableFailure(
                    "failed to sync rule " + state.getRuleId() + " at " + state.getVersion(),
                    "RuleSyncFailed"));
        }
        if (command.type() == CommandType.DELETE) {
            RuleSearchAttributes.upsertRuleStatus(RuleStatus.INACTIVE);
        }
        return CommandOutcome.succeeded(state.snapshot(queue.size()));
    }

    // Parallel fan-out: DB + cache written concurrently at the current version, both required.
    private void syncStores() {
        Promise<Void> db = Async.procedure(
            activities::writeDb, state.getRuleId(), state.getVersion(), state.copy());
        Promise<Void> cache = Async.procedure(
            activities::writeCache, state.getRuleId(), state.getVersion(), state.copy());
        Promise.allOf(db, cache).get();
    }

    private void bumpVersion() {
        // Versions are "v" + an incrementing integer (v1 -> v2 -> …).
        int next = Integer.parseInt(state.getVersion().substring(1)) + 1;
        state.setVersion("v" + next);
    }

    private void validate() {
        if (!isUuid(state.getRuleId())) {
            throw ApplicationFailure.newNonRetryableFailure(
                "ruleId must be a valid uuid", "InvalidRule");
        }
        if (isBlank(state.getCondition())) {
            throw ApplicationFailure.newNonRetryableFailure(
                "condition must not be blank", "InvalidRule");
        }
        if (isBlank(state.getConsequence())) {
            throw ApplicationFailure.newNonRetryableFailure(
                "consequence must not be blank", "InvalidRule");
        }
    }

    private void rejectIfDeleting() {
        if (deleteRequested) {
            throw new IllegalArgumentException("rule is being deleted; no further edits accepted");
        }
    }

    private static void requireNonBlank(String value, String field) {
        if (isBlank(value)) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    // UUID.fromString is a pure, deterministic parse — safe to call in workflow code.
    private static boolean isUuid(String value) {
        if (value == null) {
            return false;
        }
        try {
            UUID.fromString(value);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
