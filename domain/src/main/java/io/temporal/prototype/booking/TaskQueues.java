// Task-queue name constant owned by the booking domain.
// Each domain owns its own queue names (the payment domain's queue lives in payment/PaymentNexus),
// so no domain reaches into another's constants.
package io.temporal.prototype.booking;

public final class TaskQueues {

    // Hosts BookingWorkflow and its activities (validate, reserve/cancel flight + hotel, issue).
    public static final String BOOKING_TASK_QUEUE = "booking-task-queue";

    private TaskQueues() {
    }
}
