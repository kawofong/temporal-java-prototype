// Result of the signature telemetry query against the telemetry store: how many devices matched the
// failure signature, and their ids. Drives whether/what downstream ticket + alarm are created.
package io.temporal.prototype.fleet.models;

import java.util.List;

public record TelemetryResult(int failingDeviceCount, List<String> failingDeviceIds) {
}
