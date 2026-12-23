package com.yxnp.dto;

/**
 * 管理员新增农产品分类请求。id、状态和创建时间由服务端控制。
 */
public class CategoryCreateRequest {

    private String categoryName;

    private String description;

    private Integer sortOrder;

    public CategoryCreateRequest() {
    }

    public CategoryCreateRequest(String categoryName, String description, Integer sortOrder) {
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
