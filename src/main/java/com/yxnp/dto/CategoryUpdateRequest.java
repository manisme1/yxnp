package com.yxnp.dto;

/**
 * 管理员修改农产品分类基本信息请求。只允许修改名称、说明和排序值。
 */
public class CategoryUpdateRequest {

    private String categoryName;

    private String description;

    private Integer sortOrder;

    public CategoryUpdateRequest() {
    }

    public CategoryUpdateRequest(String categoryName, String description, Integer sortOrder) {
        this.categoryName = categoryName;
        this.description = description;
        this.sortOrder = sortOrder;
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
}
