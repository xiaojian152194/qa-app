package com.hep.qa.auth.dto;

import com.hep.qa.user.UserEntity;

/**
 * 登录 / 修改密码成功后的响应体：token + 当前用户视图。
 */
public class LoginResponse {

    private String token;

    private UserView user;

    public LoginResponse() {
    }

    public LoginResponse(String token, UserView user) {
        this.token = token;
        this.user = user;
    }

    public String getToken() {
        return token;
    }

    public void setToken(String token) {
        this.token = token;
    }

    public UserView getUser() {
        return user;
    }

    public void setUser(UserView user) {
        this.user = user;
    }

    /**
     * 对外暴露的用户信息，绝不包含 passwordHash。
     */
    public static class UserView {

        private long id;

        private String username;

        private String displayName;

        private String role;

        private boolean mustChangePassword;

        public UserView() {
        }

        public UserView(long id, String username, String displayName, String role, boolean mustChangePassword) {
            this.id = id;
            this.username = username;
            this.displayName = displayName;
            this.role = role;
            this.mustChangePassword = mustChangePassword;
        }

        public static UserView from(UserEntity entity) {
            return new UserView(
                    entity.getId(),
                    entity.getUsername(),
                    entity.getDisplayName(),
                    entity.getRoleCode(),
                    entity.isMustChangePassword()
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

        public boolean isMustChangePassword() {
            return mustChangePassword;
        }

        public void setMustChangePassword(boolean mustChangePassword) {
            this.mustChangePassword = mustChangePassword;
        }
    }
}
