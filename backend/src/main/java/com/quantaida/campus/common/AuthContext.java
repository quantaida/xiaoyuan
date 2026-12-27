package com.quantaida.campus.common;

public final class AuthContext {
    private static final ThreadLocal<LoginUser> HOLDER = new ThreadLocal<>();

    private AuthContext() {
    }

    public static void set(LoginUser user) {
        HOLDER.set(user);
    }

    public static LoginUser get() {
        return HOLDER.get();
    }

    public static LoginUser require() {
        LoginUser u = HOLDER.get();
        if (u == null) {
            throw BizException.unauthorized("登录已失效，请重新登录");
        }
        return u;
    }

    public static boolean isPlatform() {
        LoginUser u = HOLDER.get();
        return u != null && u.isPlatform();
    }

    public static void clear() {
        HOLDER.remove();
    }
}
