package com.hep.qa.record;

import com.hep.qa.common.ApiResponse;
import com.hep.qa.common.PageResult;
import com.hep.qa.record.dto.BatchDeleteRequest;
import com.hep.qa.record.dto.QaRecordView;
import com.hep.qa.security.RequireRole;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;

/**
 * 问答记录查询与删除接口（仅管理员）。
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
            @RequestParam(value = "to", required = false) String to) {
        return ApiResponse.ok(qaRecordService.page(page, size, userId, user, keyword, from, to));
    }

    @GetMapping("/{id}")
    public ApiResponse<QaRecordView> detail(@PathVariable("id") long id) {
        return ApiResponse.ok(qaRecordService.detail(id));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable("id") long id) {
        qaRecordService.delete(id);
        return ApiResponse.ok(null);
    }

    /** 批量删除，返回实际删除条数 */
    @PostMapping("/batch-delete")
    public ApiResponse<Integer> batchDelete(@Valid @RequestBody BatchDeleteRequest request) {
        return ApiResponse.ok(qaRecordService.deleteBatch(request.getIds()));
    }

    /** 删除全部问答记录，返回实际删除条数 */
    @DeleteMapping
    public ApiResponse<Integer> deleteAll() {
        return ApiResponse.ok(qaRecordService.deleteAll());
    }
}
