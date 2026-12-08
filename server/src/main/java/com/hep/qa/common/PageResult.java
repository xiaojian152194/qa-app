package com.hep.qa.common;

import java.util.ArrayList;
import java.util.List;

/**
 * 统一分页返回结构：{@code {total, list}}。
 *
 * @param <T> 列表元素类型
 */
public class PageResult<T> {

    /** 满足条件的总记录数（不受分页限制） */
    private long total;

    /** 当前页数据 */
    private List<T> list;

    public PageResult() {
        this(0L, new ArrayList<T>());
    }

    public PageResult(long total, List<T> list) {
        this.total = total;
        this.list = list == null ? new ArrayList<T>() : list;
    }

    public long getTotal() {
        return total;
    }

    public void setTotal(long total) {
        this.total = total;
    }

    public List<T> getList() {
        return list;
    }

    public void setList(List<T> list) {
        this.list = list;
    }
}
