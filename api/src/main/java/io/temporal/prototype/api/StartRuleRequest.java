// Request body to create a rule (POST /api/v1/rules) — the RuleDefinition fields. ruleId is the
// caller-supplied business key (a uuid); a blank ruleId is filled in with a generated one. version
// and status are not accepted here: a new rule always starts at v1 / ACTIVE.
package io.temporal.prototype.api;

public record StartRuleRequest(
    String ruleId,
    String condition,
    String consequence,
    String description) {
}
