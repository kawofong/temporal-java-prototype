// Mutable state of a business rule — the entity workflow's source of truth, returned by the query
// and carried across continue-as-new. A plain mutable POJO so Temporal's Jackson converter
// round-trips it as both the workflow input/output and an activity argument.
package io.temporal.prototype.rule.models;

public class RuleState {

    // Version a freshly created rule starts at; the workflow bumps it on every successful edit.
    public static final String INITIAL_VERSION = "v1";

    private String ruleId;
    private String condition;
    private String consequence;
    private String description;
    // Workflow-owned, auto-bumped (v1 -> v2 -> …); never set by a caller.
    private String version;
    // Workflow-owned: ACTIVE on create and after each edit, INACTIVE once deleted.
    private RuleStatus status;
    // Depth of the re-sync command queue, so the UI can show that an edit is still in flight.
    private int pendingCommands;

    public RuleState() {
    }

    // Builds the initial state for a new rule from the caller's definition: v1 / ACTIVE. The version
    // and status defaults live here (not with the caller) so a new rule always starts the same way.
    public static RuleState forCreate(RuleDefinition definition) {
        RuleState state = new RuleState();
        state.ruleId = definition.ruleId();
        state.condition = definition.condition();
        state.consequence = definition.consequence();
        state.description = definition.description();
        state.version = INITIAL_VERSION;
        state.status = RuleStatus.ACTIVE;
        state.pendingCommands = 0;
        return state;
    }

    // Deep-ish copy (all fields are immutable values) used to snapshot state for @WorkflowInit and
    // for per-command outcomes, so a later mutation can't retroactively change an already-returned
    // result.
    public RuleState copy() {
        RuleState copy = new RuleState();
        copy.ruleId = ruleId;
        copy.condition = condition;
        copy.consequence = consequence;
        copy.description = description;
        copy.version = version;
        copy.status = status;
        copy.pendingCommands = pendingCommands;
        return copy;
    }

    // A copy with pendingCommands set to the live queue depth. Used by the query and per-command
    // results so the caller sees how many re-syncs are still queued without the canonical state
    // having to track it.
    public RuleState snapshot(int queueDepth) {
        RuleState snapshot = copy();
        snapshot.pendingCommands = queueDepth;
        return snapshot;
    }

    public String getRuleId() {
        return ruleId;
    }

    public void setRuleId(String ruleId) {
        this.ruleId = ruleId;
    }

    public String getCondition() {
        return condition;
    }

    public void setCondition(String condition) {
        this.condition = condition;
    }

    public String getConsequence() {
        return consequence;
    }

    public void setConsequence(String consequence) {
        this.consequence = consequence;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getVersion() {
        return version;
    }

    public void setVersion(String version) {
        this.version = version;
    }

    public RuleStatus getStatus() {
        return status;
    }

    public void setStatus(RuleStatus status) {
        this.status = status;
    }

    public int getPendingCommands() {
        return pendingCommands;
    }

    public void setPendingCommands(int pendingCommands) {
        this.pendingCommands = pendingCommands;
    }
}
