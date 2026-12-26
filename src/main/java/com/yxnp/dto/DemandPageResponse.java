package com.yxnp.dto;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 采购需求分页查询响应。
 */
public class DemandPageResponse<T> {

    private final List<T> records;

    private final long total;

    private final int page;

    private final int pageSize;

    private final long totalPages;

    public DemandPageResponse(List<T> records, long total, int page, int pageSize) {
        List<T> safeRecords = records == null
                ? Collections.<T>emptyList() : records;
        this.records = Collections.unmodifiableList(
                new ArrayList<T>(safeRecords));
        this.total = total;
        this.page = page;
        this.pageSize = pageSize;
        this.totalPages = total <= 0L ? 0L
                : total / pageSize + (total % pageSize == 0L ? 0L : 1L);
    }

    public List<T> getRecords() {
        return records;
    }

    public long getTotal() {
        return total;
    }

    public int getPage() {
        return page;
    }

    public int getPageSize() {
        return pageSize;
    }

    public long getTotalPages() {
        return totalPages;
    }
}
