// Mock activity implementation for the rule domain. No external calls — each write stands in for a
// real datastore so the prototype runs end-to-end. Both writes are deliberately flaky (fail early
// attempts) so the demo shows Temporal retrying them to success; because they are keyed on
// (ruleId, version), a retry after a partial success overwrites the same record. @Component is
// required for the Spring Boot starter to auto-register the handlers on the worker.
package io.temporal.prototype.rule;

import io.temporal.activity.Activity;
import io.temporal.prototype.common.DemoLatency;
import io.temporal.prototype.rule.models.RuleState;
import io.temporal.spring.boot.ActivityImpl;
import org.springframework.stereotype.Component;

@Component
@ActivityImpl(taskQueues = TaskQueues.RULE_TASK_QUEUE)
public class RuleActivitiesImpl implements RuleActivities {

    // Both writes succeed from this attempt on, so the demo shows a couple of retries first.
    private static final int WRITE_SUCCEEDS_ON_ATTEMPT = 3;

    @Override
    public void writeDb(String ruleId, String version, RuleState state) {
        flakyWrite(version);
    }

    @Override
    public void writeCache(String ruleId, String version, RuleState state) {
        flakyWrite(version);
    }

    // Fails on earlier attempts so the default retry policy visibly drives the write to success.
    // Idempotent by (ruleId, version) in a real store, so retrying an already-applied write is safe.
    private void flakyWrite(String version) {
        DemoLatency.simulate(50, 200);
        int attempt = Activity.getExecutionContext().getInfo().getAttempt();
        if (attempt < WRITE_SUCCEEDS_ON_ATTEMPT) {
            throw new RuntimeException("Store unavailable at " + version + " (attempt " + attempt + ")");
        }
    }
}
