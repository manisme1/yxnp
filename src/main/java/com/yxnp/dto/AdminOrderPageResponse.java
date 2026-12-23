package com.yxnp.dto;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 管理员订单分页响应。
 */
public class AdminOrderPageResponse {

    private final List<AdminOrderResponse> records;

    private final long total;

    private final int page;

    private final int pageSize;

    private final long totalPages;

    public AdminOrderPageResponse(List<AdminOrderResponse> records, long total,
                                  int page, int pageSize) {
        List<AdminOrderResponse> safeRecords = records == null
                ? Collections.<AdminOrderResponse>emptyList() : records;
        this.records = Collections.unmodifiableList(
                new ArrayList<AdminOrderResponse>(safeRecords));
        this.total = total;
        this.page = page;
        this.pageSize = pageSize;
        this.totalPages = total <= 0L ? 0L
                : total / pageSize + (total % pageSize == 0L ? 0L : 1L);
    }

    public List<AdminOrderResponse> getRecords() {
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
