package com.yxnp.dto;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 订单分页查询响应。
 * 只返回当前页订单及分页统计，不包含数据库内部信息。
 */
public class OrderPageResponse {

    private final List<OrderDetailResponse> records;

    private final long total;

    private final int page;

    private final int pageSize;

    private final long totalPages;

    public OrderPageResponse(List<OrderDetailResponse> records, long total, int page, int pageSize) {
        List<OrderDetailResponse> safeRecords = records == null
                ? Collections.<OrderDetailResponse>emptyList() : records;
        this.records = Collections.unmodifiableList(
                new ArrayList<OrderDetailResponse>(safeRecords));
        this.total = total;
        this.page = page;
        this.pageSize = pageSize;
        this.totalPages = total <= 0L ? 0L
                : total / pageSize + (total % pageSize == 0L ? 0L : 1L);
    }

    public List<OrderDetailResponse> getRecords() {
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
