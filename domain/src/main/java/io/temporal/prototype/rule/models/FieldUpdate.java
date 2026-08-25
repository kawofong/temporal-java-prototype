// Payload of the field-edit updates (updateCondition / updateConsequence / updateDescription):
// the new value for the single field the update targets.
package io.temporal.prototype.rule.models;

public record FieldUpdate(String value) {
}
