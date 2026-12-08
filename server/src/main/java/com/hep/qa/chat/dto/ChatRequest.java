package com.hep.qa.chat.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;
import java.util.Map;

/**
 * POST /api/chat/completions 请求体，字段与前端保持一致。
 */
public class ChatRequest {

    private List<ChatMessage> messages;

    private Boolean stream;

    /** 前端高级配置，后端不解读，原样透传。 */
    @JsonProperty("advanced_config")
    private Map<String, Object> advancedConfig;

    public List<ChatMessage> getMessages() {
        return messages;
    }

    public void setMessages(List<ChatMessage> messages) {
        this.messages = messages;
    }

    public Boolean getStream() {
        return stream;
    }

    public void setStream(Boolean stream) {
        this.stream = stream;
    }

    public Map<String, Object> getAdvancedConfig() {
        return advancedConfig;
    }

    public void setAdvancedConfig(Map<String, Object> advancedConfig) {
        this.advancedConfig = advancedConfig;
    }
}
