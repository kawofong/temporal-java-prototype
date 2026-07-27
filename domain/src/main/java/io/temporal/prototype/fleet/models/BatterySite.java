// A battery site record from the battery database: an installation of energy devices in the region.
// deviceCount feeds the telemetry query's scope.
package io.temporal.prototype.fleet.models;

public record BatterySite(String siteId, String name, int deviceCount) {
}
