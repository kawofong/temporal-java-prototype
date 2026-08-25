// The custom Visibility search attribute the rule workflow upserts. It must be registered in every
// environment (temporal:dev mise task, demo-setup.sh, and each test via env.registerSearchAttribute)
// or the upsert hangs. Uses the typed SearchAttributeKey API (not the deprecated Map overload).
package io.temporal.prototype.rule;

import io.temporal.common.SearchAttributeKey;
import io.temporal.prototype.rule.models.RuleStatus;
import io.temporal.workflow.Workflow;

public final class RuleSearchAttributes {

    // The attribute name, referenced by env registration and the Visibility query builder.
    public static final String RULE_STATUS_NAME = "ruleStatus";
    public static final SearchAttributeKey<String> RULE_STATUS =
        SearchAttributeKey.forKeyword(RULE_STATUS_NAME);

    private RuleSearchAttributes() {
    }

    public static void upsertRuleStatus(RuleStatus status) {
        if (status != null) {
            Workflow.upsertTypedSearchAttributes(RULE_STATUS.valueSet(status.name()));
        }
    }
}
