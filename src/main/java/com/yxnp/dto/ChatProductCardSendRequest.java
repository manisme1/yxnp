package com.yxnp.dto;

/**
 * 商品卡片发送请求。
 *
 * <p>请求只接收供应信息 ID。商品名称、价格、图片等快照由服务端根据供应信息生成，
 * 客户端即使提交同名字段也不会绑定到该请求对象。</p>
 */
public class ChatProductCardSendRequest {

    private Long supplyInfoId;

    public ChatProductCardSendRequest() {
    }

    public ChatProductCardSendRequest(Long supplyInfoId) {
        this.supplyInfoId = supplyInfoId;
    }

    public Long getSupplyInfoId() {
        return supplyInfoId;
    }

    public void setSupplyInfoId(Long supplyInfoId) {
        this.supplyInfoId = supplyInfoId;
    }
}
