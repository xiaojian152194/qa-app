package com.hep.qa.user.dto;

import javax.validation.constraints.Email;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;

/**
 * 新建用户请求。
 */
public class UserCreateRequest {

    /** 登录名，必须是邮箱格式（与初始管理员 admin@inspur.com 保持一致） */
    @NotBlank(message = "用户名不能为空")
    @Email(message = "用户名格式不正确，应为邮箱地址")
    @Size(max = 64, message = "用户名长度不能超过 64 位")
    private String username;

    @NotBlank(message = "显示名称不能为空")
    @Size(max = 64, message = "显示名称长度不能超过 64 位")
    private String displayName;

    @NotBlank(message = "密码不能为空")
    @Size(min = 6, max = 64, message = "密码长度需为 6-64 位")
    private String password;

    /** admin / user，缺省为 user */
    @Pattern(regexp = "admin|user", message = "角色只能是 admin 或 user")
    private String role;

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

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }
}
