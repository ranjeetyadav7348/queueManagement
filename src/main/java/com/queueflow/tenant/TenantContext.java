package com.queueflow.tenant;

import java.util.function.Supplier;

/**
 * Carries the current request's tenant id (and a narrow auth-lookup bypass flag) across
 * the thread for the lifetime of one request. {@code TenantAwareDataSource} reads this on
 * every connection checkout and applies it as Postgres session GUCs that the row-level
 * security policies key off - this is what actually enforces tenant isolation, not the
 * application's queries. MUST be cleared at the end of every request (filters do this in
 * a finally block) or a pooled thread will carry stale tenant context into the next
 * unrelated request.
 */
public final class TenantContext {

    private static final ThreadLocal<Long> TENANT_ID = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> BYPASS = new ThreadLocal<>();

    private TenantContext() {}

    public static void setTenantId(Long tenantId) {
        TENANT_ID.set(tenantId);
    }

    public static Long getTenantId() {
        return TENANT_ID.get();
    }

    public static boolean isBypass() {
        return Boolean.TRUE.equals(BYPASS.get());
    }

    public static void clear() {
        TENANT_ID.remove();
        BYPASS.remove();
    }

    /**
     * Runs {@code action} with cross-tenant read access for the one query that has to find
     * a tenant before it can be known - logging a doctor in by phone number. Scoped to
     * exactly this call; never leaks into the rest of the request.
     */
    public static <T> T runWithBypass(Supplier<T> action) {
        BYPASS.set(true);
        try {
            return action.get();
        } finally {
            BYPASS.remove();
        }
    }
}
