// Entry point for the worker application.
// Runs headless and registers Temporal workers for the domain's workflows, activities, and Nexus
// services via the Spring Boot starter's auto-discovery.
package io.temporal.prototype;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

// This class lives at the io.temporal.prototype root so Spring's default component scan covers every
// domain (booking, payment, and any future one), instantiating their @Component activity/Nexus beans
// without an explicit scanBasePackages list. Keep this package aligned with the starter's
// workers-auto-discovery.packages (application.yml); a narrower scan silently drops a domain's
// activity/Nexus handlers while its workflows still register.
@SpringBootApplication
public class WorkersApplication {

    public static void main(String[] args) {
        SpringApplication.run(WorkersApplication.class, args);
    }
}
