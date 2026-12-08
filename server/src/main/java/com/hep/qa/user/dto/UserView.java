package com.hep.qa.user.dto;

import com.hep.qa.common.DateTimes;
import com.hep.qa.user.UserEntity;

/**
 * 用户管理接口对外视图，绝不包含 passwordHash。
 */
public class UserView {

    private long id;

    private String username;

    private String displayName;

    private String role;

    /** 1 启用 / 0 禁用 */
    private int status;

    private boolean mustChangePassword;

    /** yyyy-MM-dd HH:mm:ss */
    private String createdAt;

    /** yyyy-MM-dd HH:mm:ss，从未登录时为 null */
    private String lastLoginAt;

    public UserView() {
    }

    public UserView(long id, String username, String displayName, String role, int status,
                    boolean mustChangePassword, String createdAt, String lastLoginAt) {
        this.id = id;
        this.username = username;
        this.displayName = displayName;
        this.role = role;
        this.status = status;
        this.mustChangePassword = mustChangePassword;
        this.createdAt = createdAt;
        this.lastLoginAt = lastLoginAt;
    }

    public static UserView from(UserEntity entity) {
        if (entity == null) {
            return null;
        }
        return new UserView(
                entity.getId(),
                entity.getUsername(),
                entity.getDisplayName(),
                entity.getRoleCode(),
                entity.getStatus(),
                entity.isMustChangePassword(),
                DateTimes.format(entity.getCreatedAt()),
                DateTimes.format(entity.getLastLoginAt())
        );
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public int getStatus() {
        return status;
    }

    public void setStatus(int status) {
        this.status = status;
    }

    public boolean isMustChangePassword() {
        return mustChangePassword;
    }

    public void setMustChangePassword(boolean mustChangePassword) {
        this.mustChangePassword = mustChangePassword;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(String createdAt) {
        this.createdAt = createdAt;
    }

    public String getLastLoginAt() {
        return lastLoginAt;
    }

    public void setLastLoginAt(String lastLoginAt) {
        this.lastLoginAt = lastLoginAt;
    }
}
