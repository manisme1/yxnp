package com.yxnp.dto;

import java.util.List;

/**
 * 当前用户可访问的聊天会话分页响应。
 */
public class ChatConversationPageResponse {

    private final List<ChatConversationSummaryResponse> records;

    private final long total;

    private final int page;

    private final int pageSize;

    private final int totalPages;

    public ChatConversationPageResponse(List<ChatConversationSummaryResponse> records, long total,
                                        int page, int pageSize, int totalPages) {
        this.records = records;
        this.total = total;
        this.page = page;
        this.pageSize = pageSize;
        this.totalPages = totalPages;
    }

    public List<ChatConversationSummaryResponse> getRecords() {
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
