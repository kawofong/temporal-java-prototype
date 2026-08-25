// Builds the Visibility list queries that back GET /api/v1/rules. Kept as a pure string builder,
// separate from the client call, because TestWorkflowEnvironment does not implement
// ListWorkflowExecutions — so this is unit-testable in isolation while the list flow itself is
// verified against a real dev server.
package io.temporal.prototype.rule;

import io.temporal.prototype.rule.models.RuleStatus;

public final class RuleVisibilityQuery {

    // The @WorkflowMethod's declaring interface name, i.e. the WorkflowType recorded in Visibility.
    public static final String WORKFLOW_TYPE = "RuleWorkflow";

    private RuleVisibilityQuery() {
    }

    // All rule workflows, any status.
    public static String all() {
        return "WorkflowType = '" + WORKFLOW_TYPE + "'";
    }

    // All rule workflows in a given status (e.g. ACTIVE), or all if status is null.
    public static String forStatus(RuleStatus status) {
        if (status == null) {
            return all();
        }
        return all() + " AND " + RuleSearchAttributes.RULE_STATUS_NAME + " = '" + status.name() + "'";
    }
}
