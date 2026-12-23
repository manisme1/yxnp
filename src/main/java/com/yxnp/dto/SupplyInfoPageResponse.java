package com.yxnp.dto;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 供应信息分页响应。
 */
public class SupplyInfoPageResponse {

    private final List<SupplyInfoResponse> records;

    private final long total;

    private final int page;

    private final int pageSize;

    private final long totalPages;

    public SupplyInfoPageResponse(List<SupplyInfoResponse> records, long total,
                                  int page, int pageSize) {
        List<SupplyInfoResponse> safeRecords = records == null
                ? Collections.<SupplyInfoResponse>emptyList() : records;
        this.records = Collections.unmodifiableList(
                new ArrayList<SupplyInfoResponse>(safeRecords));
        this.total = total;
        this.page = page;
        this.pageSize = pageSize;
        this.totalPages = total <= 0L ? 0L
                : total / pageSize + (total % pageSize == 0L ? 0L : 1L);
    }

    public List<SupplyInfoResponse> getRecords() {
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
