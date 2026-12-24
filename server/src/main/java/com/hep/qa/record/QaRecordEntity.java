package com.hep.qa.record;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 问答记录实体，字段与 schema.sql 的 qa_record 表一一对应。
 */
public class QaRecordEntity {

    private long id;

    private long userId;

    private String username;

    /** 前端会话 id：同一会话内的多轮问答共用，用于历史和删除 */
    private String conversationId;

    private String sessionId;

    private String serverSessionId;

    private String question;

    private String answer;

    /** 引用原文 JSON（详情接口返回，列表接口置空） */
    private String citationsJson;

    private String model;

    private Integer promptTokens;

    private Integer completionTokens;

    private Integer totalTokens;

    /** 首 token 响应时间（毫秒） */
    private Integer firstTokenRt;

    /** 生成速度（token/s） */
    private BigDecimal tokensPerSec;

    /** 总耗时（毫秒） */
    private Integer costMs;

    /** pending / success / error / stopped */
    private String status;

    private String errorMsg;

    private LocalDateTime createdAt;

    private LocalDateTime finishedAt;

    /** 软删除标记：0 正常，1 已删除 */
    private boolean deleted;

    /** 删除操作人 id / 账号与删除时间 */
    private Long deletedBy;

    private String deletedByUsername;

    private LocalDateTime deletedAt;

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public long getUserId() {
        return userId;
    }

    public void setUserId(long userId) {
        this.userId = userId;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getConversationId() {
        return conversationId;
    }

    public void setConversationId(String conversationId) {
        this.conversationId = conversationId;
    }

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    public String getServerSessionId() {
        return serverSessionId;
    }

    public void setServerSessionId(String serverSessionId) {
        this.serverSessionId = serverSessionId;
    }

    public String getQuestion() {
        return question;
    }

    public void setQuestion(String question) {
        this.question = question;
    }

    public String getAnswer() {
        return answer;
    }

    public void setAnswer(String answer) {
        this.answer = answer;
    }

    public String getCitationsJson() {
        return citationsJson;
    }

    public void setCitationsJson(String citationsJson) {
        this.citationsJson = citationsJson;
    }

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

    public Integer getCostMs() {
        return costMs;
    }

    public void setCostMs(Integer costMs) {
        this.costMs = costMs;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getErrorMsg() {
        return errorMsg;
    }

    public void setErrorMsg(String errorMsg) {
        this.errorMsg = errorMsg;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getFinishedAt() {
        return finishedAt;
    }

    public void setFinishedAt(LocalDateTime finishedAt) {
        this.finishedAt = finishedAt;
    }

    public boolean isDeleted() {
        return deleted;
    }

    public void setDeleted(boolean deleted) {
        this.deleted = deleted;
    }

    public Long getDeletedBy() {
        return deletedBy;
    }

    public void setDeletedBy(Long deletedBy) {
        this.deletedBy = deletedBy;
    }

    public String getDeletedByUsername() {
        return deletedByUsername;
    }

    public void setDeletedByUsername(String deletedByUsername) {
        this.deletedByUsername = deletedByUsername;
    }

    public LocalDateTime getDeletedAt() {
        return deletedAt;
    }

    public void setDeletedAt(LocalDateTime deletedAt) {
        this.deletedAt = deletedAt;
    }
}
