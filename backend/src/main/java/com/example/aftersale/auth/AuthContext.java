package com.example.aftersale.auth;

import com.example.aftersale.common.BusinessException;

public final class AuthContext {
    private static final ThreadLocal<CurrentUser> HOLDER = new ThreadLocal<>();

    private AuthContext() {
    }

    public static void set(CurrentUser user) {
        HOLDER.set(user);
    }

    public static CurrentUser get() {
        CurrentUser user = HOLDER.get();
        if (user == null) {
            throw BusinessException.unauthorized("AUTH_REQUIRED", "请先登录");
        }
        return user;
    }

    public static void requireAdmin() {
        if (!get().isAdmin()) {
            throw BusinessException.forbidden("没有权限执行此操作");
        }
    }

    public static void clear() {
        HOLDER.remove();
    }
}
