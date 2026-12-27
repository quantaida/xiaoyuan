package com.quantaida.campus.common;

public final class TenantContext {
    private static final ThreadLocal<Long> TENANT = new ThreadLocal<>();

    private TenantContext() {
    }

    public static void set(Long tenantId) {
        TENANT.set(tenantId == null ? 0L : tenantId);
    }

    public static Long get() {
        Long id = TENANT.get();
        return id == null ? 0L : id;
    }

    public static long require() {
        Long id = TENANT.get();
        if (id == null) {
            throw BizException.unauthorized("登录已失效，请重新登录");
        }
        return id;
    }

    public static void clear() {
        TENANT.remove();
    }
}
