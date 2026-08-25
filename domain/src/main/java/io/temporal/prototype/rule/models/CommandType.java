// The kinds of edit an update handler can enqueue onto the workflow's command loop. Each maps to a
// field change (or a delete) that the loop applies, versions, and re-syncs to both stores.
package io.temporal.prototype.rule.models;

public enum CommandType {
    UPDATE_CONDITION,
    UPDATE_CONSEQUENCE,
    UPDATE_DESCRIPTION,
    // Sets the rule INACTIVE and ends the entity run after a final store sync.
    DELETE
}
