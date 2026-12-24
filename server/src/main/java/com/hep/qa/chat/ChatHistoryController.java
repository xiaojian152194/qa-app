package com.hep.qa.chat;

import com.hep.qa.common.ApiResponse;
import com.hep.qa.record.QaRecordEntity;
import com.hep.qa.record.QaRecordRepository;
import com.hep.qa.record.dto.QaRecordView;
import com.hep.qa.security.CurrentUser;
import com.hep.qa.security.UserContext;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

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
}
