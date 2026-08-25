// The result the command loop records for a processed command, keyed by commandId so the enqueuing
// handler can pick up exactly its own. Exactly one of state (the post-sync snapshot) or failure (a
// permanent write failure to re-throw to that one handler) is set.
package io.temporal.prototype.rule.models;

import io.temporal.failure.ApplicationFailure;

public record CommandOutcome(RuleState state, ApplicationFailure failure) {

    public static CommandOutcome succeeded(RuleState state) {
        return new CommandOutcome(state, null);
    }

    public static CommandOutcome failed(ApplicationFailure failure) {
        return new CommandOutcome(null, failure);
    }
}
