package com.hep.qa.record.dto;

import com.hep.qa.common.DateTimes;
import com.hep.qa.record.QaRecordEntity;

import java.math.BigDecimal;

/**
 * 问答记录对外视图：列表接口不含 citationsJson，详情接口返回原文。
 */
public class QaRecordView {

    private long id;

    private long userId;

    private String username;

    /** 前端会话 id：同一会话的多轮问答共用 */
    private String conversationId;

    private String sessionId;

    private String serverSessionId;

    private String question;

    private String answer;

    /** 引用原文 JSON；列表接口为 null（Jackson non_null 下不输出该字段） */
    private String citationsJson;

    private String model;

    private Integer promptTokens;

    private Integer completionTokens;

    private Integer totalTokens;

    private Integer firstTokenRt;

    private BigDecimal tokensPerSec;

    private Integer costMs;

    private String status;

    private String errorMsg;

    /** yyyy-MM-dd HH:mm:ss */
    private String createdAt;

    /** yyyy-MM-dd HH:mm:ss */
    private String finishedAt;

    /** 软删除状态与审计信息 */
    private boolean deleted;

    private Long deletedBy;

    private String deletedByUsername;

    /** yyyy-MM-dd HH:mm:ss */
    private String deletedAt;

    public static QaRecordView from(QaRecordEntity entity, boolean includeCitations) {
        if (entity == null) {
            return null;
        }
        QaRecordView view = new QaRecordView();
        view.setId(entity.getId());
        view.setUserId(entity.getUserId());
        view.setUsername(entity.getUsername());
        view.setConversationId(entity.getConversationId());
        view.setSessionId(entity.getSessionId());
        view.setServerSessionId(entity.getServerSessionId());
        view.setQuestion(entity.getQuestion());
        view.setAnswer(entity.getAnswer());
        view.setCitationsJson(includeCitations ? entity.getCitationsJson() : null);
        view.setModel(entity.getModel());
        view.setPromptTokens(entity.getPromptTokens());
        view.setCompletionTokens(entity.getCompletionTokens());
        view.setTotalTokens(entity.getTotalTokens());
        view.setFirstTokenRt(entity.getFirstTokenRt());
        view.setTokensPerSec(entity.getTokensPerSec());
        view.setCostMs(entity.getCostMs());
        view.setStatus(entity.getStatus());
        view.setErrorMsg(entity.getErrorMsg());
        view.setCreatedAt(DateTimes.format(entity.getCreatedAt()));
        view.setFinishedAt(DateTimes.format(entity.getFinishedAt()));
        view.setDeleted(entity.isDeleted());
        view.setDeletedBy(entity.getDeletedBy());
        view.setDeletedByUsername(entity.getDeletedByUsername());
        view.setDeletedAt(DateTimes.format(entity.getDeletedAt()));
        return view;
    }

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

    public String getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(String createdAt) {
        this.createdAt = createdAt;
    }

    public String getFinishedAt() {
        return finishedAt;
    }

    public void setFinishedAt(String finishedAt) {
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

    public String getDeletedAt() {
        return deletedAt;
    }

    public void setDeletedAt(String deletedAt) {
        this.deletedAt = deletedAt;
    }
}
