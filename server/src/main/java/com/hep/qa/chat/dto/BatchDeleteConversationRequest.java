package com.hep.qa.chat.dto;

import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.Size;
import java.util.List;

/**
 * 批量删除当前用户历史会话请求。
 */
public class BatchDeleteConversationRequest {

    @NotEmpty(message = "请选择要删除的历史会话")
    @Size(max = 500, message = "单次最多删除 500 个会话")
    private List<String> conversationIds;

    public List<String> getConversationIds() {
        return conversationIds;
    }

    public void setConversationIds(List<String> conversationIds) {
        this.conversationIds = conversationIds;
    }
}
