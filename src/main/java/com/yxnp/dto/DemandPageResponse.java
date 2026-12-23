package com.yxnp.dto;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 采购需求分页查询响应。
 */
public class DemandPageResponse {

    private final List<DemandResponse> records;

    private final long total;

    private final int page;

    private final int pageSize;

    private final long totalPages;

    public DemandPageResponse(List<DemandResponse> records, long total, int page, int pageSize) {
        List<DemandResponse> safeRecords = records == null
                ? Collections.<DemandResponse>emptyList() : records;
        this.records = Collections.unmodifiableList(
                new ArrayList<DemandResponse>(safeRecords));
        this.total = total;
        this.page = page;
        this.pageSize = pageSize;
        this.totalPages = total <= 0L ? 0L
                : total / pageSize + (total % pageSize == 0L ? 0L : 1L);
    }

    public List<DemandResponse> getRecords() {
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
