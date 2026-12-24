package com.hep.qa.record;

import com.hep.qa.common.ApiResponse;
import com.hep.qa.common.PageResult;
import com.hep.qa.record.dto.QaRecordView;
import com.hep.qa.security.RequireRole;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 问答记录查询接口（仅管理员，只读；用户删除会话走 /api/chat/history）。
 */
@RestController
@RequestMapping("/api/qa-records")
@RequireRole("admin")
public class QaRecordController {

    private final QaRecordService qaRecordService;

    public QaRecordController(QaRecordService qaRecordService) {
        this.qaRecordService = qaRecordService;
    }

    @GetMapping
    public ApiResponse<PageResult<QaRecordView>> list(
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "size", defaultValue = "10") int size,
            @RequestParam(value = "userId", required = false) Long userId,
            @RequestParam(value = "user", required = false) String user,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "from", required = false) String from,
            @RequestParam(value = "to", required = false) String to,
            @RequestParam(value = "deleted", required = false) Boolean deleted) {
        return ApiResponse.ok(qaRecordService.page(page, size, userId, user, keyword, from, to, deleted));
    }

    @GetMapping("/{id}")
    public ApiResponse<QaRecordView> detail(@PathVariable("id") long id) {
        return ApiResponse.ok(qaRecordService.detail(id));
    }

}
