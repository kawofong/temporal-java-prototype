// Shared constants for the payment domain's Nexus wiring.
// The task queue hosts the Nexus service handler; the endpoint is what callers (the booking
// workflow) target.
package io.temporal.prototype.payment;

import io.temporal.prototype.common.ResourcePrefix;

public final class PaymentNexus {

    // Task queue the payment worker polls and where the Nexus service handler runs. Owned by the
    // payment domain (the booking domain reaches payment only over the Nexus endpoint below).
    public static final String TASK_QUEUE = "payment-task-queue";

    // Nexus endpoint name callers route to. Prefixed by RESOURCE_PREFIX because Nexus endpoints are
    // account-scoped on Temporal Cloud, so deployments sharing an account need distinct names. Must
    // match the endpoint created by scripts/demo-setup.sh (same RESOURCE_PREFIX + base).
    public static final String ENDPOINT = ResourcePrefix.prefixed("payment-ep");

    private PaymentNexus() {
    }
}
