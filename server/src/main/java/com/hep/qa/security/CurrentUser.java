package com.hep.qa.security;

/**
 * 当前请求的登录用户快照（来自 JWT）。
 */
public class CurrentUser {

    private final long id;

    private final String username;

    private final String role;

    private final boolean mustChangePassword;

    public CurrentUser(long id, String username, String role, boolean mustChangePassword) {
        this.id = id;
        this.username = username;
        this.role = role;
        this.mustChangePassword = mustChangePassword;
    }

    public long getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public String getRole() {
        return role;
    }

    public boolean isMustChangePassword() {
        return mustChangePassword;
    }
}
