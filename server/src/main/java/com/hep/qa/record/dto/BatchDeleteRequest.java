package com.hep.qa.record.dto;

import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.Size;
import java.util.List;

/**
 * 批量删除问答记录请求。
 */
public class BatchDeleteRequest {

    @NotEmpty(message = "请选择要删除的记录")
    @Size(max = 500, message = "单次最多删除 500 条记录")
    private List<Long> ids;

    public List<Long> getIds() {
        return ids;
    }

    public void setIds(List<Long> ids) {
        this.ids = ids;
    }
}
