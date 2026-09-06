package com.nacionservicios.emv.tenancy;

/**
 * Thread-local holder for the current tenant identifier. Allows resolving the
 * tenant across application layers without passing it as a parameter.
 * Must be cleared after processing each request.
 */
public final class TenantContext {

    private static final ThreadLocal<String> TENANT_ID_HOLDER = new ThreadLocal<>();

    private TenantContext() {
    }

    /**
     * Set the current tenant identifier in the thread-local context.
     */
    public static void set(String tenantId) {
        TENANT_ID_HOLDER.set(tenantId);
    }

    /**
     * Get the current tenant identifier, or null if not set.
     */
    public static String get() {
        return TENANT_ID_HOLDER.get();
    }

    /**
     * Clear the tenant identifier from the thread-local context.
     */
    public static void clear() {
        TENANT_ID_HOLDER.remove();
    }

    /**
     * Check if a tenant has been set in the current context.
     */
    public static boolean isSet() {
        return TENANT_ID_HOLDER.get() != null;
    }
}
