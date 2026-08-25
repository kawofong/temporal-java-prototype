// Maps between a rule's business key and its workflow id. The workflow id is rule/{ruleId}, so the
// built-in WorkflowId index already covers ruleId (no custom search attribute needed) and the list
// flow recovers the ruleId by stripping the prefix.
package io.temporal.prototype.rule;

public final class RuleWorkflowId {

    public static final String PREFIX = "rule/";

    private RuleWorkflowId() {
    }

    public static String of(String ruleId) {
        return PREFIX + ruleId;
    }

    // Recovers the ruleId from a workflow id, tolerating an id that lacks the prefix.
    public static String ruleIdOf(String workflowId) {
        return workflowId.startsWith(PREFIX) ? workflowId.substring(PREFIX.length()) : workflowId;
    }
}
