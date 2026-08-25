// Caller-supplied definition of a business rule: the immutable business key plus the mutable
// fields. version and status are deliberately absent — they are workflow-owned (a new rule always
// starts at v1 / ACTIVE), so a caller can never set them.
package io.temporal.prototype.rule.models;

public record RuleDefinition(
    // Immutable business key: a caller-generated uuid. Becomes the workflow id suffix (rule/{ruleId}).
    String ruleId,
    String condition,
    String consequence,
    // Optional: may be blank.
    String description) {
}
