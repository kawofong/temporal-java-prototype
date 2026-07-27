// An alarm raised on the service desk against a service ticket, so on-call responders are paged.
package io.temporal.prototype.fleet.models;

public record Alarm(String alarmId, String severity) {
}
