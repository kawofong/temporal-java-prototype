// Response returned when a rule is created or copied: the ruleId (the workflow id suffix, used as the
// path id for subsequent calls) and a short message. Copy reuses this shape to return the new id.
package io.temporal.prototype.api;

public record StartRuleResponse(String ruleId, String message) {
}
