// Activity interface for the rule domain. The two writes stand in for the rule's database and cache;
// both are flaky (fail early attempts) and keyed on (ruleId, version) so the default infinite-retry
// policy can drive them to success without duplicating or corrupting a record.
package io.temporal.prototype.rule;

import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import io.temporal.prototype.rule.models.RuleState;

@ActivityInterface
public interface RuleActivities {

    // Persists the rule to the database at the given version. Runs in parallel with writeCache.
    @ActivityMethod
    void writeDb(String ruleId, String version, RuleState state);

    // Persists the rule to the cache at the given version. Runs in parallel with writeDb.
    @ActivityMethod
    void writeCache(String ruleId, String version, RuleState state);
}
