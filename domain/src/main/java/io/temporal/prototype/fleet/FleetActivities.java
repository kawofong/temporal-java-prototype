// Activity interface for the fleet domain. Each activity stands in for a real external system:
// the battery database, the telemetry store, and the (flaky) service desk. Implementations are mocks.
package io.temporal.prototype.fleet;

import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import io.temporal.prototype.fleet.models.Alarm;
import io.temporal.prototype.fleet.models.BatterySite;
import io.temporal.prototype.fleet.models.ServiceTicket;
import io.temporal.prototype.fleet.models.TelemetryResult;
import java.util.List;

@ActivityInterface
public interface FleetActivities {

    // Battery database: return the region's battery site records.
    @ActivityMethod
    List<BatterySite> queryBatterySites(String region);

    // Telemetry store: run the signature query over the region's sites to detect failing devices.
    @ActivityMethod
    TelemetryResult executeTelemetryQuery(String region, List<BatterySite> sites);

    // Service desk (flaky): open a service ticket for the detected failures.
    @ActivityMethod
    ServiceTicket createServiceTicket(String region, int failingDeviceCount);

    // Service desk (flaky): raise an alarm against the ticket so responders are paged.
    @ActivityMethod
    Alarm createAlarm(String ticketId, int failingDeviceCount);
}
