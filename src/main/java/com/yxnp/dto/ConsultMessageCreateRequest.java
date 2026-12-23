package com.yxnp.dto;

/**
 * 采购商发送咨询请求。发送人、接收人、已读状态和回复字段均由服务端控制。
 */
public class ConsultMessageCreateRequest {

    private Long supplyInfoId;

    private String content;

    public ConsultMessageCreateRequest() {
    }

    public ConsultMessageCreateRequest(Long supplyInfoId, String content) {
        this.supplyInfoId = supplyInfoId;
        this.content = content;
    }

    public Long getSupplyInfoId() {
        return supplyInfoId;
    }

    public void setSupplyInfoId(Long supplyInfoId) {
        this.supplyInfoId = supplyInfoId;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }
}
