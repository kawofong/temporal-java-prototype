// Entry point for the worker application.
// Runs headless and registers Temporal workers for the domain's workflows, activities, and Nexus
// services via the Spring Boot starter's auto-discovery.
package io.temporal.prototype.workers;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(scanBasePackages = {
    "io.temporal.prototype.workers",
    "io.temporal.prototype.booking",
    "io.temporal.prototype.payment"
})
public class WorkersApplication {

    public static void main(String[] args) {
        SpringApplication.run(WorkersApplication.class, args);
    }
}
