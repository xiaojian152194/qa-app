package com.hep.qa.common;

/**
 * 分页参数归一化：页码最小 1，每页条数限制在 1..100。
 *
 * <p>各列表接口共用，避免各 Controller 重复实现边界处理。</p>
 */
public final class PageParams {

    public static final int DEFAULT_PAGE = 1;

    public static final int DEFAULT_SIZE = 10;

    public static final int MAX_SIZE = 100;

    private PageParams() {
    }

    public static int page(Integer page) {
        if (page == null || page.intValue() < 1) {
            return DEFAULT_PAGE;
        }
        return page.intValue();
    }

    public static int size(Integer size) {
        if (size == null) {
            return DEFAULT_SIZE;
        }
        int value = size.intValue();
        if (value < 1) {
            return 1;
        }
        return Math.min(value, MAX_SIZE);
    }

    public static int offset(int page, int size) {
        long offset = (long) (page - 1) * size;
        return offset > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) offset;
    }
}
