// One queued edit awaiting processing by the workflow's command loop. commandId (a deterministic
// Workflow.randomUUID) lets the enqueuing update handler await its own command's outcome without
// blocking behind unrelated commands. value is unused for a DELETE.
package io.temporal.prototype.rule.models;

public record Command(String commandId, CommandType type, String value) {
}
