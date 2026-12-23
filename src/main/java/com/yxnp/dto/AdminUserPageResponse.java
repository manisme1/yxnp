package com.yxnp.dto;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 管理员用户分页查询响应。
 */
public class AdminUserPageResponse {

    private final List<AdminUserResponse> records;

    private final long total;

    private final int page;

    private final int pageSize;

    private final long totalPages;

    public AdminUserPageResponse(List<AdminUserResponse> records, long total,
                                 int page, int pageSize) {
        List<AdminUserResponse> safeRecords = records == null
                ? Collections.<AdminUserResponse>emptyList() : records;
        this.records = Collections.unmodifiableList(
                new ArrayList<AdminUserResponse>(safeRecords));
        this.total = total;
        this.page = page;
        this.pageSize = pageSize;
        this.totalPages = total <= 0L ? 0L
                : total / pageSize + (total % pageSize == 0L ? 0L : 1L);
    }

    public List<AdminUserResponse> getRecords() {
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
