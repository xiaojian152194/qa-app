package com.hep.qa.chat;

import com.hep.qa.common.ApiResponse;
import com.hep.qa.chat.dto.BatchDeleteConversationRequest;
import com.hep.qa.record.QaRecordEntity;
import com.hep.qa.record.QaRecordRepository;
import com.hep.qa.record.dto.QaRecordView;
import com.hep.qa.security.CurrentUser;
import com.hep.qa.security.UserContext;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.util.ArrayList;
import java.util.List;

/**
 * 当前登录用户自己的问答历史（跨设备同步用，普通用户也可访问）。
 */
@RestController
@RequestMapping("/api/chat/history")
public class ChatHistoryController {

    private static final int DEFAULT_LIMIT = 200;

    private static final int MAX_LIMIT = 500;

    private final QaRecordRepository qaRecordRepository;

    public ChatHistoryController(QaRecordRepository qaRecordRepository) {
        this.qaRecordRepository = qaRecordRepository;
    }

    @GetMapping
    public ApiResponse<List<QaRecordView>> history(
            @RequestParam(value = "limit", defaultValue = "200") int limit) {
        CurrentUser user = UserContext.require();
        int safeLimit = limit <= 0 ? DEFAULT_LIMIT : Math.min(limit, MAX_LIMIT);
        List<QaRecordEntity> rows = qaRecordRepository.listByUser(user.getId(), safeLimit);
        List<QaRecordView> views = new ArrayList<QaRecordView>(rows.size());
        for (QaRecordEntity row : rows) {
            views.add(QaRecordView.from(row, true));
        }
        return ApiResponse.ok(views);
    }

    /** 当前用户已删除的会话 id，用于跨设备清理本地历史缓存 */
    @GetMapping("/deleted")
    public ApiResponse<List<String>> deletedConversations() {
        CurrentUser user = UserContext.require();
        return ApiResponse.ok(qaRecordRepository.listDeletedConversationIds(user.getId()));
    }

    /**
     * 删除当前用户自己的某个会话（软删除，保留审计信息供管理员查看）。
     *
     * @return 实际标记删除的问答记录数
     */
    @DeleteMapping("/{conversationId}")
    public ApiResponse<Integer> delete(@PathVariable("conversationId") String conversationId) {
        CurrentUser user = UserContext.require();
        if (conversationId == null || conversationId.trim().isEmpty()) {
            return ApiResponse.ok(0);
        }
        String key = conversationId.length() > 64 ? conversationId.substring(0, 64) : conversationId;
        return ApiResponse.ok(qaRecordRepository.softDeleteConversation(
                user.getId(), key, user.getId(), user.getUsername()));
    }

    /**
     * 批量删除当前用户自己的历史会话（软删除，保留删除人/删除时间审计）。
     *
     * @return 实际标记删除的问答记录数
     */
    @PostMapping("/batch-delete")
    public ApiResponse<Integer> batchDelete(
            @Valid @RequestBody BatchDeleteConversationRequest request) {
        CurrentUser user = UserContext.require();
        List<String> ids = new ArrayList<String>();
        for (String id : request.getConversationIds()) {
            if (id == null || id.trim().isEmpty()) {
                continue;
            }
            String value = id.trim();
            ids.add(value.length() > 64 ? value.substring(0, 64) : value);
        }
        if (ids.isEmpty()) {
            return ApiResponse.ok(0);
        }
        return ApiResponse.ok(qaRecordRepository.softDeleteConversations(
                user.getId(), ids, user.getId(), user.getUsername()));
    }
}
