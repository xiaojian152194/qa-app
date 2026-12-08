package com.hep.qa.security;

import com.hep.qa.common.ApiException;

/**
 * 基于 ThreadLocal 的登录用户上下文，由 {@link AuthInterceptor} 写入与清理。
 */
public final class UserContext {

    private static final ThreadLocal<CurrentUser> HOLDER = new ThreadLocal<CurrentUser>();

    private UserContext() {
    }

    public static void set(CurrentUser user) {
        HOLDER.set(user);
    }

    public static CurrentUser get() {
        return HOLDER.get();
    }

    public static void clear() {
        HOLDER.remove();
    }

    /**
     * 获取当前用户，未登录时抛 401。
     */
    public static CurrentUser require() {
        CurrentUser user = HOLDER.get();
        if (user == null) {
            throw new ApiException(401, "未登录");
        }
        return user;
    }
}
