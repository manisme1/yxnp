package com.yxnp.dto;

import java.util.List;

/**
 * 单个会话的聊天消息分页响应。
 */
public class ChatMessagePageResponse {

    private final List<ChatMessageResponse> records;

    private final long total;

    private final int page;

    private final int pageSize;

    private final int totalPages;

    public ChatMessagePageResponse(List<ChatMessageResponse> records, long total,
                                   int page, int pageSize, int totalPages) {
        this.records = records;
        this.total = total;
        this.page = page;
        this.pageSize = pageSize;
        this.totalPages = totalPages;
    }

    public List<ChatMessageResponse> getRecords() {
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

    public int getTotalPages() {
        return totalPages;
    }
}
