package com.quantaida.campus.common;

public final class Perm {
    private Perm() {
    }

    public static void require(String perm) {
        LoginUser u = AuthContext.require();
        if (u.isReadOnly()) {
            return; // 只读会话的写请求已在拦截器统一拦截
        }
        if ("平台超管".equals(u.getUserType()) || "学校管理员".equals(u.getUserType())) {
            return;
        }
        if (!u.getPermissions().contains(perm)) {
            throw BizException.forbidden("当前账号无权执行该操作");
        }
    }
}
