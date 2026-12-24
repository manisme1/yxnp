package com.yxnp.service;

import com.yxnp.dto.CategoryCreateRequest;
import com.yxnp.dto.CategoryResponse;
import com.yxnp.dto.CategoryStatusRequest;
import com.yxnp.dto.CategoryUpdateRequest;
import java.util.List;

/**
 * 管理员分类管理服务。
 */
public interface ProductCategoryService {

    List<CategoryResponse> getCategories();

    List<CategoryResponse> getEnabledCategories();

    CategoryResponse createCategory(CategoryCreateRequest request);

    CategoryResponse updateCategory(Long categoryId, CategoryUpdateRequest request);

    CategoryResponse updateCategoryStatus(Long categoryId, CategoryStatusRequest request);
}
