// Task-queue name constant owned by the rule domain.
// Each domain owns its own queue names, so no domain reaches into another's constants.
package io.temporal.prototype.rule;

public final class TaskQueues {

    // Hosts RuleWorkflow and its store-sync activities (writeDb, writeCache).
    public static final String RULE_TASK_QUEUE = "rule-task-queue";

    private TaskQueues() {
    }
}
