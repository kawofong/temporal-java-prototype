// Lifecycle status of a business rule, mirrored into the ruleStatus search attribute and returned
// by the query so callers can observe whether the rule is live or has been deleted.
package io.temporal.prototype.rule.models;

public enum RuleStatus {
    // Created, and after every successful edit — the rule is live.
    ACTIVE,
    // Deleted — the final edit set the rule inactive and the entity run then completes.
    INACTIVE
}
