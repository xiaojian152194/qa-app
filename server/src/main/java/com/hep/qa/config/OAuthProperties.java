package com.hep.qa.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 统一认证（CAS OAuth2.0）配置。
 *
 * <p>真实密钥只通过环境变量注入，不写入代码仓库。</p>
 */
@Component
@ConfigurationProperties(prefix = "app.oauth")
public class OAuthProperties {

    private boolean enabled = true;

    private String appId = "";

    private String appSecret = "";

    private String authorizeUrl = "https://cas.imeic.cn/cas/oauth2.0/authorize";

    private String tokenUrl = "https://cas.imeic.cn/cas/oauth2.0/accessToken";

    private String profileUrl = "https://cas.imeic.cn/cas/oauth2.0/profile";

    /** 换取 access_token 的 HTTP 方法；Demo 中 springSecurityCompliant=true 时使用 PUT */
    private String tokenMethod = "PUT";

    private String callbackUrl = "http://117.73.22.90:8999/api/auth/oauth/callback";

    private String frontendCallbackPath = "/oauth/callback";

    /** 管理员账号白名单：统一认证学/工号，逗号分隔 */
    private String adminIds = "T241801003";

    private int connectTimeoutMs = 10000;

    private int readTimeoutMs = 20000;

    public boolean isConfigured() {
        return enabled
                && appId != null && !appId.trim().isEmpty()
                && appSecret != null && !appSecret.trim().isEmpty()
                && authorizeUrl != null && !authorizeUrl.trim().isEmpty()
                && tokenUrl != null && !tokenUrl.trim().isEmpty()
                && profileUrl != null && !profileUrl.trim().isEmpty()
                && callbackUrl != null && !callbackUrl.trim().isEmpty();
    }

    public Set<String> adminIdSet() {
        if (adminIds == null || adminIds.trim().isEmpty()) {
            return Collections.emptySet();
        }
        Set<String> result = new LinkedHashSet<String>();
        for (String item : adminIds.split(",")) {
            if (item != null && !item.trim().isEmpty()) {
                result.add(item.trim());
            }
        }
        return result;
    }

    public boolean isAdmin(String id, String code) {
        Set<String> ids = adminIdSet();
        if (ids.isEmpty()) {
            return false;
        }
        return (id != null && ids.contains(id.trim()))
                || (code != null && ids.contains(code.trim()));
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getAppId() {
        return appId;
    }

    public void setAppId(String appId) {
        this.appId = appId;
    }

    public String getAppSecret() {
        return appSecret;
    }

    public void setAppSecret(String appSecret) {
        this.appSecret = appSecret;
    }

    public String getAuthorizeUrl() {
        return authorizeUrl;
    }

    public void setAuthorizeUrl(String authorizeUrl) {
        this.authorizeUrl = authorizeUrl;
    }

    public String getTokenUrl() {
        return tokenUrl;
    }

    public void setTokenUrl(String tokenUrl) {
        this.tokenUrl = tokenUrl;
    }

    public String getProfileUrl() {
        return profileUrl;
    }

    public void setProfileUrl(String profileUrl) {
        this.profileUrl = profileUrl;
    }

    public String getTokenMethod() {
        return tokenMethod;
    }

    public void setTokenMethod(String tokenMethod) {
        this.tokenMethod = tokenMethod;
    }

    public String getCallbackUrl() {
        return callbackUrl;
    }

    public void setCallbackUrl(String callbackUrl) {
        this.callbackUrl = callbackUrl;
    }

    public String getFrontendCallbackPath() {
        return frontendCallbackPath;
    }

    public void setFrontendCallbackPath(String frontendCallbackPath) {
        this.frontendCallbackPath = frontendCallbackPath;
    }

    public String getAdminIds() {
        return adminIds;
    }

    public void setAdminIds(String adminIds) {
        this.adminIds = adminIds;
    }

    public int getConnectTimeoutMs() {
        return connectTimeoutMs;
    }

    public void setConnectTimeoutMs(int connectTimeoutMs) {
        this.connectTimeoutMs = connectTimeoutMs;
    }

    public int getReadTimeoutMs() {
        return readTimeoutMs;
    }

    public void setReadTimeoutMs(int readTimeoutMs) {
        this.readTimeoutMs = readTimeoutMs;
    }
}
