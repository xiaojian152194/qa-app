package com.hep.qa.record;

import com.hep.qa.common.ApiException;
import com.hep.qa.common.PageParams;
import com.hep.qa.common.PageResult;
import com.hep.qa.record.dto.QaRecordView;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 问答记录查询业务（仅管理员使用）。
 */
@Service
public class QaRecordService {

    private final QaRecordRepository qaRecordRepository;

    public QaRecordService(QaRecordRepository qaRecordRepository) {
        this.qaRecordRepository = qaRecordRepository;
    }

    public PageResult<QaRecordView> page(Integer page, Integer size, Long userId, String user,
                                         String keyword, String from, String to) {
        int currentPage = PageParams.page(page);
        int pageSize = PageParams.size(size);
        long total = qaRecordRepository.count(userId, user, keyword, from, to);
        List<QaRecordEntity> rows = qaRecordRepository.page(
                userId, user, keyword, from, to, PageParams.offset(currentPage, pageSize), pageSize);
        List<QaRecordView> views = new ArrayList<QaRecordView>(rows.size());
        for (QaRecordEntity row : rows) {
            // 列表不返回引用原文，详情接口再返回
            views.add(QaRecordView.from(row, false));
        }
        return new PageResult<QaRecordView>(total, views);
    }

    public QaRecordView detail(long id) {
        QaRecordEntity entity = qaRecordRepository.findById(id);
        if (entity == null) {
            throw new ApiException(404, "记录不存在");
        }
        return QaRecordView.from(entity, true);
    }

    /** 删除问答记录（仅管理员），记录不存在时返回 404。 */
    public void delete(long id) {
        if (qaRecordRepository.deleteById(id) == 0) {
            throw new ApiException(404, "记录不存在");
        }
    }

    /** 批量删除，返回实际删除条数。 */
    public int deleteBatch(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            throw new ApiException(400, "请选择要删除的记录");
        }
        if (ids.size() > 500) {
            throw new ApiException(400, "单次最多删除 500 条记录");
        }
        return qaRecordRepository.deleteByIds(ids);
    }

    /** 删除全部问答记录，返回实际删除条数。 */
    public int deleteAll() {
        return qaRecordRepository.deleteAll();
    }
}
