package com.hep.qa.chat.dto;

/**
 * 问答请求中的单条消息（与前端 messages 数组一致，仅取 role / content）。
 */
public class ChatMessage {

    private String role;

    private String content;

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }
}
