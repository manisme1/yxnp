package com.yxnp.dto;

import com.yxnp.entity.ProductCategory;
import java.time.LocalDateTime;

/**
 * 管理员分类信息响应。
 */
public class CategoryResponse {

    private Long id;

    private String categoryName;

    private String description;

    private Integer sortOrder;

    private Integer status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    public CategoryResponse() {
    }

    public CategoryResponse(Long id, String categoryName, String description, Integer sortOrder,
                            Integer status, LocalDateTime createTime, LocalDateTime updateTime) {
        this.id = id;
        this.categoryName = categoryName;
        this.description = description;
        this.sortOrder = sortOrder;
        this.status = status;
        this.createTime = createTime;
        this.updateTime = updateTime;
    }

    public static CategoryResponse from(ProductCategory category) {
        if (category == null) {
            return null;
        }
        return new CategoryResponse(category.getId(), category.getCategoryName(),
                category.getDescription(), category.getSortOrder(), category.getStatus(),
                category.getCreateTime(), category.getUpdateTime());
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getCategoryName() {
        return categoryName;
    }

    public void setCategoryName(String categoryName) {
        this.categoryName = categoryName;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Integer getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(Integer sortOrder) {
        this.sortOrder = sortOrder;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }

    public LocalDateTime getCreateTime() {
        return createTime;
    }

    public void setCreateTime(LocalDateTime createTime) {
        this.createTime = createTime;
    }

    public LocalDateTime getUpdateTime() {
        return updateTime;
    }

    public void setUpdateTime(LocalDateTime updateTime) {
        this.updateTime = updateTime;
    }
}
