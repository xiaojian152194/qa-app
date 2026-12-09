package com.hep.qa.record;

import com.hep.qa.auth.LoginRecordEntity;
import com.hep.qa.auth.LoginRecordRepository;
import com.hep.qa.common.ApiResponse;
import com.hep.qa.common.PageParams;
import com.hep.qa.common.PageResult;
import com.hep.qa.record.dto.LoginRecordView;
import com.hep.qa.security.RequireRole;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;

/**
 * 登录记录查询接口（仅管理员）。
 */
@RestController
@RequestMapping("/api/login-records")
@RequireRole("admin")
public class LoginRecordController {

    private final LoginRecordRepository loginRecordRepository;

    public LoginRecordController(LoginRecordRepository loginRecordRepository) {
        this.loginRecordRepository = loginRecordRepository;
    }

    @GetMapping
    public ApiResponse<PageResult<LoginRecordView>> list(
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "size", defaultValue = "10") int size,
            @RequestParam(value = "userId", required = false) Long userId,
            @RequestParam(value = "user", required = false) String user,
            @RequestParam(value = "success", required = false) Boolean success,
            @RequestParam(value = "from", required = false) String from,
            @RequestParam(value = "to", required = false) String to) {
        int currentPage = PageParams.page(page);
        int pageSize = PageParams.size(size);
        long total = loginRecordRepository.count(userId, user, success, from, to);
        List<LoginRecordEntity> rows = loginRecordRepository.page(
                userId, user, success, from, to, PageParams.offset(currentPage, pageSize), pageSize);
        List<LoginRecordView> views = new ArrayList<LoginRecordView>(rows.size());
        for (LoginRecordEntity row : rows) {
            views.add(LoginRecordView.from(row));
        }
        return ApiResponse.ok(new PageResult<LoginRecordView>(total, views));
    }
}
