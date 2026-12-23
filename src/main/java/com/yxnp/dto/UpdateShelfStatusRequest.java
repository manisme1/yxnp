package com.yxnp.dto;

/**
 * 农户上架/下架请求：shelfStatus 只能是 0（下架）或 1（上架）。
 */
public class UpdateShelfStatusRequest {

    private Integer shelfStatus;

    public Integer getShelfStatus() {
        return shelfStatus;
    }

    public void setShelfStatus(Integer shelfStatus) {
        this.shelfStatus = shelfStatus;
    }
}
