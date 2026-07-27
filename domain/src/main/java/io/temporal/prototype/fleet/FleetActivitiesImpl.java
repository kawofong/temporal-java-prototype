// Mock activity implementation for the fleet domain. No external calls — each activity stands in for
// a real system (battery database, telemetry store, service desk) so the prototype runs end-to-end.
// The service desk is deliberately flaky so the demo shows Temporal retrying it to success under the
// default retry policy. @Component is required for the Spring Boot starter to auto-register handlers.
package io.temporal.prototype.fleet;

import io.temporal.prototype.common.DemoLatency;
import io.temporal.prototype.fleet.models.Alarm;
import io.temporal.prototype.fleet.models.BatterySite;
import io.temporal.prototype.fleet.models.ServiceTicket;
import io.temporal.prototype.fleet.models.TelemetryResult;
import io.temporal.activity.Activity;
import io.temporal.spring.boot.ActivityImpl;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
@ActivityImpl(taskQueues = TaskQueues.FLEET_TASK_QUEUE)
public class FleetActivitiesImpl implements FleetActivities {

    // Fixed mock fleet so the analysis is deterministic (and testable). A real query would page the
    // battery database and the time-series telemetry store.
    private static final int SITE_COUNT = 3;
    private static final int DEVICES_PER_SITE = 8;

    // The service desk fails on earlier attempts so the demo shows Temporal retrying to success.
    private static final int SERVICE_DESK_SUCCEEDS_ON_ATTEMPT = 3;

    @Override
    public List<BatterySite> queryBatterySites(String region) {
        DemoLatency.simulate(100, 400);
        List<BatterySite> sites = new ArrayList<>();
        for (int i = 1; i <= SITE_COUNT; i++) {
            sites.add(new BatterySite(region + "-site-" + i, "Battery Site " + i, DEVICES_PER_SITE));
        }
        return sites;
    }

    @Override
    public TelemetryResult executeTelemetryQuery(String region, List<BatterySite> sites) {
        DemoLatency.simulate(200, 600);
        // Mock signature query: flag the first device of each site as matching the failure signature.
        List<String> failing = new ArrayList<>();
        for (BatterySite site : sites) {
            failing.add(site.siteId() + "-device-1");
        }
        return new TelemetryResult(failing.size(), failing);
    }

    @Override
    public ServiceTicket createServiceTicket(String region, int failingDeviceCount) {
        DemoLatency.simulate(100, 500);
        failIfFlaky("Service desk unavailable creating ticket");
        return new ServiceTicket(
            "ticket-" + region,
            failingDeviceCount + " battery device(s) matched the failure signature in " + region);
    }

    @Override
    public Alarm createAlarm(String ticketId, int failingDeviceCount) {
        DemoLatency.simulate(100, 500);
        failIfFlaky("Service desk unavailable creating alarm");
        // Escalate severity with the blast radius so on-call routing reflects impact.
        String severity = failingDeviceCount >= 3 ? "CRITICAL" : "WARNING";
        return new Alarm("alarm-" + ticketId, severity);
    }

    // Fails on earlier attempts to mimic a flaky service desk; the default retry policy drives the
    // activity to success on a later attempt.
    private static void failIfFlaky(String message) {
        int attempt = Activity.getExecutionContext().getInfo().getAttempt();
        if (attempt < SERVICE_DESK_SUCCEEDS_ON_ATTEMPT) {
            throw new RuntimeException(message + " (attempt " + attempt + ")");
        }
    }
}
