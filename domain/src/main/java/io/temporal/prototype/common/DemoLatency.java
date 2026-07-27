// Shared helper for the artificial processing delay that mock activities use to mimic downstream
// system latency, making activity execution visible in the timeline when running the prototype.
package io.temporal.prototype.common;

import java.util.concurrent.ThreadLocalRandom;

public final class DemoLatency {

    // System property that gates the artificial delay. Defaults to enabled so real runs keep the
    // latency; tests set it to false (see build.gradle) to avoid waiting in real time.
    private static final String ENABLED_PROPERTY = "prototype.simulateDelays";

    private DemoLatency() {
    }

    // Sleeps a random duration in [minMillis, maxMillis) to mimic downstream system latency,
    // unless the delay is disabled via the prototype.simulateDelays system property.
    public static void simulate(int minMillis, int maxMillis) {
        if (!Boolean.parseBoolean(System.getProperty(ENABLED_PROPERTY, "true"))) {
            return;
        }
        try {
            Thread.sleep(ThreadLocalRandom.current().nextInt(minMillis, maxMillis));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
