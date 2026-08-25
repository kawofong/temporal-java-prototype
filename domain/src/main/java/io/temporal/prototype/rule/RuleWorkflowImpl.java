// Rule entity workflow. One long-lived run per rule holds its state as the source of truth and, on
// every create/edit/delete, re-syncs the rule to two flaky stores (DB + cache) in parallel. Edits
// arrive as updates that enqueue a command and await only their own outcome; a single-command drain
// loop serializes the writes and keeps the version sequence deterministic. Continue-as-new keeps the
// otherwise-unbounded entity history in check — weekly, on demand via signal, or when the server
// suggests it.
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
import io.temporal.workflow.WorkflowQueue;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@WorkflowImpl(taskQueues = TaskQueues.RULE_TASK_QUEUE)
public class RuleWorkflowImpl implements RuleWorkflow {

    // How long a single run serves the entity before handing off to a fresh one.
    static final Duration CONTINUE_AS_NEW_INTERVAL = Duration.ofDays(7);
    // static final Duration CONTINUE_AS_NEW_INTERVAL = Duration.ofSeconds(30);

    private final RuleState state;

    private static final int QUEUE_CAPACITY = 100;

    private final WorkflowQueue<Command> queue = Workflow.newWorkflowQueue(QUEUE_CAPACITY);
    private int queueDepth = 0;
    // commandId -> outcome, so each update handler picks up exactly its own command's result.
    private final Map<String, CommandOutcome> outcomes = new HashMap<>();
    // Set once a delete has been accepted, so later edit/delete validators reject.
    private boolean deleteRequested = false;
    // Set by the forceContinueAsNew signal; cleared implicitly, since each run starts a new instance.
    private boolean forceContinueAsNew = false;
    // Elapses CONTINUE_AS_NEW_INTERVAL into this run. Its completion is a workflow event, which is
    // what re-evaluates the command loop's await condition — so the roll lands on time even when no
    // edit ever arrives. Started in runRule, once per run.
    private Promise<Void> continueAsNewTimer;

    private final RuleActivities activities = Workflow.newActivityStub(
        RuleActivities.class,
        ActivityOptions.newBuilder()
            .setStartToCloseTimeout(Duration.ofSeconds(10))
            .build());

    @WorkflowInit
    public RuleWorkflowImpl(RuleState initial) {
        this.state = initial.copy();
    }

    @Override
    public RuleState runRule(RuleState initial) {
        // A continued run inherits already-validated, already-synced state; only a fresh start
        // validates and does the initial v1 write.
        boolean freshStart = Workflow.getInfo().getContinuedExecutionRunId().isEmpty();
        if (freshStart) {
            validate();
        }

        RuleSearchAttributes.upsertRuleStatus(state.getStatus());
        if (freshStart) {
            syncStores();
        }

        // Per run, so every continued run gets a full interval of its own.
        continueAsNewTimer = Workflow.newTimer(CONTINUE_AS_NEW_INTERVAL);

        while (true) {
            Workflow.await(() -> queue.peek() != null
                || (shouldContinueAsNew() && Workflow.isEveryHandlerFinished()));

            // Drain one command at a time so the DB+cache writes serialize and versions stay ordered.
            for (Command command = queue.poll(); command != null; command = queue.poll()) {
                queueDepth--;
                CommandOutcome outcome = process(command);
                outcomes.put(command.commandId(), outcome);

                // Delete committed: settle anything queued behind it, wait for those handlers to
                // observe their outcome, then end the run and return the final INACTIVE state.
                if (outcome.failure() == null && command.type() == CommandType.DELETE) {
                    failCommandsQueuedBehindDelete();
                    Workflow.await(Workflow::isEveryHandlerFinished);
                    return state;
                }
            }

            if (shouldContinueAsNew() && Workflow.isEveryHandlerFinished()) {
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

    // ── Signals ──────────────────────────────────────────────────────────────────────────────

    @Override
    public void forceContinueAsNew() {
        // Only flags the intent: the loop performs the roll at its next safe point (queue drained,
        // handlers finished), so an in-flight edit still commits on this run.
        forceContinueAsNew = true;
    }

    @Override
    public RuleState getRule() {
        // Read-only: a fresh snapshot carrying the live queue depth; the canonical state is untouched.
        return state.snapshot(queueDepth);
    }

    // ── Internals ────────────────────────────────────────────────────────────────────────────

    // Whether this run should hand the entity over to a fresh one: an operator asked for it, the
    // weekly interval elapsed, or history has grown enough for the server to suggest it. Read from
    // the command loop's await condition, so every trigger here also wakes the loop.
    private boolean shouldContinueAsNew() {
        return forceContinueAsNew
            || continueAsNewTimer.isCompleted()
            || Workflow.getInfo().isContinueAsNewSuggested();
    }

    // Settles every command still queued when the rule was deleted. Their edits can no longer be
    // applied, and the run is about to end — so each gets a failure to raise at its own caller.
    // Without this the handler would wait forever on an outcome the loop will never record, which
    // also means isEveryHandlerFinished would never come true.
    private void failCommandsQueuedBehindDelete() {
        for (Command abandoned = queue.poll(); abandoned != null; abandoned = queue.poll()) {
            queueDepth--;
            outcomes.put(
                abandoned.commandId(),
                CommandOutcome.failed(ApplicationFailure.newNonRetryableFailure(
                    "rule " + state.getRuleId() + " was deleted before this edit was applied",
                    "RuleDeleted")));
        }
    }

    // Enqueues one command with a deterministic id and blocks until the loop records ITS outcome.
    private RuleState enqueueAndAwait(CommandType type, String value) {
        String commandId = Workflow.randomUUID().toString();
        // offer(), not the blocking put(): a handler parked inside put() on a full queue could still
        // be waiting when a delete ends the run, stranding it on an outcome nobody will record.
        // Failing the edit outright keeps every handler's fate decided by the loop alone.
        if (!queue.offer(new Command(commandId, type, value))) {
            throw ApplicationFailure.newNonRetryableFailure(
                "rule " + state.getRuleId() + " has too many edits queued; retry shortly",
                "RuleBusy");
        }
        queueDepth++;
        if (type == CommandType.DELETE) {
            // Set after the offer succeeds (and not in the validator, which must stay read-only), so
            // a rejected delete does not leave the rule refusing every later edit.
            deleteRequested = true;
        }
        // Wait only on our own command — not on the queue draining or a shared marker, which would
        // block this handler behind unrelated commands enqueued after it.
        Workflow.await(() -> outcomes.containsKey(commandId));
        CommandOutcome outcome = outcomes.remove(commandId); // remove keeps outcomes bounded
        if (outcome.failure() != null) {
            throw outcome.failure();
        }
        return outcome.state();
    }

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
        return CommandOutcome.succeeded(state.snapshot(queueDepth));
    }

    private void syncStores() {
        Promise<Void> db = Async.procedure(
            activities::writeDb, state.getRuleId(), state.getVersion(), state.copy());
        Promise<Void> cache = Async.procedure(
            activities::writeCache, state.getRuleId(), state.getVersion(), state.copy());
        Promise.allOf(db, cache).get();
    }

    private void bumpVersion() {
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
