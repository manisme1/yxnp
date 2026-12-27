package com.yxnp.dto;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 管理员操作日志分页查询响应。
 */
public class OperationLogPageResponse {

    private final List<OperationLogResponse> records;

    private final long total;

    private final int page;

    private final int pageSize;

    private final long totalPages;

    public OperationLogPageResponse(List<OperationLogResponse> records, long total,
                                    int page, int pageSize) {
        List<OperationLogResponse> safeRecords = records == null
                ? Collections.<OperationLogResponse>emptyList() : records;
        this.records = Collections.unmodifiableList(
                new ArrayList<OperationLogResponse>(safeRecords));
        this.total = total;
        this.page = page;
        this.pageSize = pageSize;
        this.totalPages = total <= 0L ? 0L
                : total / pageSize + (total % pageSize == 0L ? 0L : 1L);
    }

    public List<OperationLogResponse> getRecords() {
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
