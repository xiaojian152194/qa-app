package com.hep.qa.record.dto;

import com.hep.qa.auth.LoginRecordEntity;
import com.hep.qa.common.DateTimes;

/**
 * 登录记录对外视图。
 */
public class LoginRecordView {

    private long id;

    /** 用户不存在（登录名错误）时为 null */
    private Long userId;

    private String username;

    private boolean success;

    private String ip;

    private String userAgent;

    private String message;

    /** yyyy-MM-dd HH:mm:ss */
    private String loginAt;

    public static LoginRecordView from(LoginRecordEntity entity) {
        if (entity == null) {
            return null;
        }
        LoginRecordView view = new LoginRecordView();
        view.setId(entity.getId());
        view.setUserId(entity.getUserId());
        view.setUsername(entity.getUsername());
        view.setSuccess(entity.isSuccess());
        view.setIp(entity.getIp());
        view.setUserAgent(entity.getUserAgent());
        view.setMessage(entity.getMessage());
        view.setLoginAt(DateTimes.format(entity.getLoginAt()));
        return view;
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public boolean isSuccess() {
        return success;
    }

    public void setSuccess(boolean success) {
        this.success = success;
    }

    public String getIp() {
        return ip;
    }

    public void setIp(String ip) {
        this.ip = ip;
    }

    public String getUserAgent() {
        return userAgent;
    }

    public void setUserAgent(String userAgent) {
        this.userAgent = userAgent;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public String getLoginAt() {
        return loginAt;
    }

    public void setLoginAt(String loginAt) {
        this.loginAt = loginAt;
    }
}
