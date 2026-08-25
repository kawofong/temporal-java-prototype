// Workflow interface for the rule entity: one long-lived run per business rule holding its state as
// the source of truth across create -> edit -> delete. Field edits and delete are updates (each
// blocks until its own re-sync commits and returns the new state); the current state is a query.
package io.temporal.prototype.rule;

import io.temporal.prototype.rule.models.FieldUpdate;
import io.temporal.prototype.rule.models.RuleState;
import io.temporal.workflow.QueryMethod;
import io.temporal.workflow.SignalMethod;
import io.temporal.workflow.UpdateMethod;
import io.temporal.workflow.UpdateValidatorMethod;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

@WorkflowInterface
public interface RuleWorkflow {

    // Runs for the rule's whole lifecycle and returns the final (INACTIVE) state once deleted. Takes
    // the full RuleState (not just the definition) so continue-as-new can carry version + status; the
    // caller supplies only the definition fields (version/status default to v1/ACTIVE via forCreate).
    @WorkflowMethod
    RuleState runRule(RuleState initial);

    // Observable state, including pendingCommands (queue depth) so the UI can show a re-sync in flight.
    @QueryMethod
    RuleState getRule();

    // Each edit returns the post-sync state so the caller sees the new version. It blocks until ITS
    // OWN command is processed — never until the whole queue drains — so a fast edit does not inherit
    // the latency of a slow one queued behind it.
    @UpdateMethod
    RuleState updateCondition(FieldUpdate update);

    @UpdateValidatorMethod(updateName = "updateCondition")
    void validateUpdateCondition(FieldUpdate update);

    @UpdateMethod
    RuleState updateConsequence(FieldUpdate update);

    @UpdateValidatorMethod(updateName = "updateConsequence")
    void validateUpdateConsequence(FieldUpdate update);

    @UpdateMethod
    RuleState updateDescription(FieldUpdate update);

    @UpdateValidatorMethod(updateName = "updateDescription")
    void validateUpdateDescription(FieldUpdate update);

    // Idempotent: sets the rule INACTIVE, syncs a final time, and ends the run. A second delete on an
    // already-deleting rule is rejected by the validator.
    @UpdateMethod
    RuleState deleteRule();

    @UpdateValidatorMethod(updateName = "deleteRule")
    void validateDeleteRule();

    // Rolls the entity onto a fresh run at the next safe point, so a long-lived rule can be moved
    // onto a newer workflow build on demand instead of waiting out the weekly roll. Fire-and-forget:
    // the rule's state (including its version) carries over untouched, so this is safe to re-send.
    @SignalMethod
    void forceContinueAsNew();
}
