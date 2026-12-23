package com.yxnp.dto;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 咨询消息分页查询响应。
 */
public class ConsultMessagePageResponse {

    private final List<ConsultMessageResponse> records;

    private final long total;

    private final int page;

    private final int pageSize;

    private final long totalPages;

    public ConsultMessagePageResponse(List<ConsultMessageResponse> records, long total,
                                      int page, int pageSize) {
        List<ConsultMessageResponse> safeRecords = records == null
                ? Collections.<ConsultMessageResponse>emptyList() : records;
        this.records = Collections.unmodifiableList(
                new ArrayList<ConsultMessageResponse>(safeRecords));
        this.total = total;
        this.page = page;
        this.pageSize = pageSize;
        this.totalPages = total <= 0L ? 0L
                : total / pageSize + (total % pageSize == 0L ? 0L : 1L);
    }

    public List<ConsultMessageResponse> getRecords() {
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
