// Applies the configurable RESOURCE_PREFIX to shared resource names so multiple deployments can
// coexist. Today only Nexus endpoint names are prefixed — they are account-scoped on Temporal
// Cloud, so a shared account needs distinct names — but other resource types can adopt this later.
// The prefix is resolved once at class load (a deployment constant), so it is safe to reference
// from workflow code.
package io.temporal.prototype.common;

public final class ResourcePrefix {

    // Default prefix when RESOURCE_PREFIX is unset. Kept in sync with the same default in
    // scripts/demo-setup.sh so the Java side and the provisioning script always agree.
    public static final String DEFAULT = "temporal-java-prototype";

    private static final String PREFIX = resolve();

    private ResourcePrefix() {
    }

    private static String resolve() {
        String value = System.getenv("RESOURCE_PREFIX");
        return value == null || value.isBlank() ? DEFAULT : value;
    }

    // The active prefix (the RESOURCE_PREFIX env var, or the default).
    public static String value() {
        return PREFIX;
    }

    // Prefixes a base resource name, e.g. "payment-ep" -> "temporal-java-prototype-payment-ep".
    public static String prefixed(String base) {
        return PREFIX + "-" + base;
    }
}
