package com.hep.qa.chat;

import java.math.BigDecimal;

/**
 * 从 SFM statistics 事件中解析出的模型与 token / 速度指标。
 */
public class ChatStatistics {

    private String model;

    private Integer promptTokens;

    private Integer completionTokens;

    private Integer totalTokens;

    /** 首 token 响应时间（毫秒） */
    private Integer firstTokenRt;

    /** 生成速度（token/s） */
    private BigDecimal tokensPerSec;

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public Integer getPromptTokens() {
        return promptTokens;
    }

    public void setPromptTokens(Integer promptTokens) {
        this.promptTokens = promptTokens;
    }

    public Integer getCompletionTokens() {
        return completionTokens;
    }

    public void setCompletionTokens(Integer completionTokens) {
        this.completionTokens = completionTokens;
    }

    public Integer getTotalTokens() {
        return totalTokens;
    }

    public void setTotalTokens(Integer totalTokens) {
        this.totalTokens = totalTokens;
    }

    public Integer getFirstTokenRt() {
        return firstTokenRt;
    }

    public void setFirstTokenRt(Integer firstTokenRt) {
        this.firstTokenRt = firstTokenRt;
    }

    public BigDecimal getTokensPerSec() {
        return tokensPerSec;
    }

    public void setTokensPerSec(BigDecimal tokensPerSec) {
        this.tokensPerSec = tokensPerSec;
    }
}
