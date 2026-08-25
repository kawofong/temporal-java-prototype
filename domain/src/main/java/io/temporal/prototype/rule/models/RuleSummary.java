// One row of the rules list (GET /api/v1/rules), built from the Visibility API: the ruleId recovered
// from the workflow id and the ruleStatus search attribute. State detail lives behind getRule().
package io.temporal.prototype.rule.models;

public record RuleSummary(String ruleId, RuleStatus status) {
}
