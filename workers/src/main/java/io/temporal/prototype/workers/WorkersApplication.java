// Entry point for the worker application.
// Runs headless and registers Temporal workers for the domain's workflows, activities, and Nexus
// services via the Spring Boot starter's auto-discovery.
package io.temporal.prototype.workers;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

// Scan the whole io.temporal.prototype tree so Spring instantiates every domain's @Component
// activity/Nexus beans. This must cover the same packages as the starter's workers-auto-discovery
// (application.yml); if it scans a narrower set, a domain's activities silently fail to register
// while its workflows still do.
@SpringBootApplication(scanBasePackages = "io.temporal.prototype")
public class WorkersApplication {

    public static void main(String[] args) {
        SpringApplication.run(WorkersApplication.class, args);
    }
}
