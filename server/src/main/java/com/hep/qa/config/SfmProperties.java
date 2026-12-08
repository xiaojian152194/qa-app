package com.hep.qa.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;

/**
 * SFM 平台接入配置（application.yml 的 app.sfm.*）。
 */
@Component
@ConfigurationProperties(prefix = "app.sfm")
public class SfmProperties {

    /** 网关根地址，例如 https://ai-yuliao.hep.com.cn */
    private String baseUrl;

    /** 调用 SFM 的 API Key（Authorization: Bearer）。 */
    private String appKey;

    /** 应用编码，作为 appCode 请求头。 */
    private String appCode;

    /** 知识库接口使用的 workspace 编码。 */
    private String workspaceCode;

    /**
     * 启动即校验 base-url，配置错误直接 fail-fast，避免运行时才暴露空地址。
     */
    @PostConstruct
    public void validate() {
        String base = baseUrl == null ? "" : baseUrl.trim();
        if (base.isEmpty()) {
            throw new IllegalStateException("app.sfm.base-url 未配置");
        }
        if (!base.startsWith("http://") && !base.startsWith("https://")) {
            throw new IllegalStateException("app.sfm.base-url 必须以 http:// 或 https:// 开头");
        }
    }

    /**
     * 是否已配置密钥；未配置时问答 / 知识库代理直接返回 500，避免把空 Bearer 发到网关。
     */
    public boolean isConfigured() {
        return appKey != null && !appKey.trim().isEmpty();
    }

    /**
     * 拼接网关绝对地址，容忍 base-url 末尾多余的斜杠。
     */
    public String resolve(String path) {
        String base = baseUrl == null ? "" : baseUrl.trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base + path;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public String getAppKey() {
        return appKey;
    }

    public void setAppKey(String appKey) {
        this.appKey = appKey;
    }

    public String getAppCode() {
        return appCode;
    }

    public void setAppCode(String appCode) {
        this.appCode = appCode;
    }

    public String getWorkspaceCode() {
        return workspaceCode;
    }

    public void setWorkspaceCode(String workspaceCode) {
        this.workspaceCode = workspaceCode;
    }
}
