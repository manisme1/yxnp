package com.yxnp.dto;

/**
 * 管理员审核采购需求请求。审核状态只能为 1（通过）或 2（驳回）。
 */
public class DemandAuditRequest {

    private Integer auditStatus;

    private String auditRemark;

    public DemandAuditRequest() {
    }

    public DemandAuditRequest(Integer auditStatus, String auditRemark) {
        this.auditStatus = auditStatus;
        this.auditRemark = auditRemark;
    }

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
