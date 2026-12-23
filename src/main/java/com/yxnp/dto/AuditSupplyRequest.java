package com.yxnp.dto;

/**
 * 管理员供应信息审核请求：auditStatus 1 通过，2 驳回。
 */
public class AuditSupplyRequest {

    private Integer auditStatus;

    private String auditRemark;

    public Integer getAuditStatus() {
        return auditStatus;
    }

    public void setAuditStatus(Integer auditStatus) {
        this.auditStatus = auditStatus;
    }

    public String getAuditRemark() {
        return auditRemark;
    }

    public void setAuditRemark(String auditRemark) {
        this.auditRemark = auditRemark;
    }
}
