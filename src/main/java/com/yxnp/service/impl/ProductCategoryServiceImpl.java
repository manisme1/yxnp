package com.yxnp.service.impl;

import com.yxnp.dto.CategoryCreateRequest;
import com.yxnp.dto.CategoryResponse;
import com.yxnp.dto.CategoryStatusRequest;
import com.yxnp.dto.CategoryUpdateRequest;
import com.yxnp.entity.ProductCategory;
import com.yxnp.exception.CategoryBusinessException;
import com.yxnp.mapper.ProductCategoryMapper;
import com.yxnp.service.ProductCategoryService;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 分类管理服务实现。分类名称唯一性由应用检查和数据库唯一索引共同保障。
 */
@Service
public class ProductCategoryServiceImpl implements ProductCategoryService {

    private static final int STATUS_DISABLED = 0;

    private static final int STATUS_ENABLED = 1;

    private static final int MAX_CATEGORY_NAME_LENGTH = 50;

    private static final int MAX_DESCRIPTION_LENGTH = 255;

    private final ProductCategoryMapper productCategoryMapper;

    public ProductCategoryServiceImpl(ProductCategoryMapper productCategoryMapper) {
        this.productCategoryMapper = productCategoryMapper;
    }

    @Override
    public List<CategoryResponse> getCategories() {
        List<ProductCategory> categories = productCategoryMapper.selectAllCategories();
        return toResponses(categories);
    }

    @Override
    public List<CategoryResponse> getEnabledCategories() {
        List<ProductCategory> categories = productCategoryMapper.selectEnabledCategories();
        return toResponses(categories);
    }

    private List<CategoryResponse> toResponses(List<ProductCategory> categories) {
        if (categories == null || categories.isEmpty()) {
            return Collections.emptyList();
        }
        List<CategoryResponse> responses = new ArrayList<CategoryResponse>(categories.size());
        for (ProductCategory category : categories) {
            responses.add(CategoryResponse.from(category));
        }
        return responses;
    }

    @Override
    @Transactional
    public CategoryResponse createCategory(CategoryCreateRequest request) {
        if (request == null) {
            throw CategoryBusinessException.invalidRequest("分类请求不能为空");
        }
        String categoryName = normalizeCategoryName(request.getCategoryName());
        validateDescription(request.getDescription());
        Integer sortOrder = request.getSortOrder() == null
                ? Integer.valueOf(0) : request.getSortOrder();

        if (productCategoryMapper.selectCategoryByName(categoryName) != null) {
            throw CategoryBusinessException.categoryNameAlreadyExists();
        }

        ProductCategory category = new ProductCategory();
        category.setCategoryName(categoryName);
        category.setDescription(request.getDescription());
        category.setSortOrder(sortOrder);
        category.setStatus(STATUS_ENABLED);
        try {
            int inserted = productCategoryMapper.insertCategory(category);
            if (inserted != 1) {
                throw new IllegalStateException("分类新增失败");
            }
        } catch (DuplicateKeyException ex) {
            throw CategoryBusinessException.categoryNameAlreadyExists();
        }
        if (category.getId() == null) {
            throw new IllegalStateException("分类新增后未取得主键");
        }
        ProductCategory saved = productCategoryMapper.selectCategoryById(category.getId());
        if (saved == null) {
            throw new IllegalStateException("分类新增后查询失败");
        }
        return CategoryResponse.from(saved);
    }

    @Override
    @Transactional
    public CategoryResponse updateCategory(Long categoryId, CategoryUpdateRequest request) {
        validateCategoryId(categoryId);
        if (request == null) {
            throw CategoryBusinessException.invalidRequest("分类请求不能为空");
        }
        String categoryName = normalizeCategoryName(request.getCategoryName());
        validateDescription(request.getDescription());
        if (request.getSortOrder() == null) {
            throw CategoryBusinessException.invalidRequest("排序值必须是整数");
        }

        ProductCategory existing = productCategoryMapper.selectCategoryById(categoryId);
        if (existing == null) {
            throw CategoryBusinessException.categoryNotFound();
        }
        ProductCategory sameName = productCategoryMapper.selectCategoryByName(categoryName);
        if (sameName != null && !categoryId.equals(sameName.getId())) {
            throw CategoryBusinessException.categoryNameAlreadyExists();
        }

        ProductCategory update = new ProductCategory();
        update.setId(categoryId);
        update.setCategoryName(categoryName);
        update.setDescription(request.getDescription());
        update.setSortOrder(request.getSortOrder());
        try {
            productCategoryMapper.updateCategory(update);
        } catch (DuplicateKeyException ex) {
            throw CategoryBusinessException.categoryNameAlreadyExists();
        }
        ProductCategory latest = productCategoryMapper.selectCategoryById(categoryId);
        if (latest == null) {
            throw CategoryBusinessException.categoryNotFound();
        }
        return CategoryResponse.from(latest);
    }

    @Override
    @Transactional
    public CategoryResponse updateCategoryStatus(Long categoryId, CategoryStatusRequest request) {
        validateCategoryId(categoryId);
        if (request == null || request.getStatus() == null
                || (request.getStatus().intValue() != STATUS_DISABLED
                && request.getStatus().intValue() != STATUS_ENABLED)) {
            throw CategoryBusinessException.invalidRequest("分类状态只能是0或1");
        }
        ProductCategory existing = productCategoryMapper.selectCategoryById(categoryId);
        if (existing == null) {
            throw CategoryBusinessException.categoryNotFound();
        }
        if (request.getStatus().equals(existing.getStatus())) {
            return CategoryResponse.from(existing);
        }
        int updated = productCategoryMapper.updateCategoryStatus(
                categoryId, request.getStatus());
        if (updated != 1) {
            throw CategoryBusinessException.categoryNotFound();
        }
        ProductCategory latest = productCategoryMapper.selectCategoryById(categoryId);
        if (latest == null) {
            throw CategoryBusinessException.categoryNotFound();
        }
        return CategoryResponse.from(latest);
    }

    private String normalizeCategoryName(String categoryName) {
        if (categoryName == null) {
            throw CategoryBusinessException.invalidRequest("分类名称不能为空");
        }
        String normalized = categoryName.trim();
        if (normalized.isEmpty()) {
            throw CategoryBusinessException.invalidRequest("分类名称不能为空");
        }
        if (normalized.length() > MAX_CATEGORY_NAME_LENGTH) {
            throw CategoryBusinessException.invalidRequest("分类名称长度不能超过50");
        }
        return normalized;
    }

    private void validateDescription(String description) {
        if (description != null && description.length() > MAX_DESCRIPTION_LENGTH) {
            throw CategoryBusinessException.invalidRequest("分类说明长度不能超过255");
        }
    }

    private void validateCategoryId(Long categoryId) {
        if (categoryId == null || categoryId.longValue() <= 0L) {
            throw CategoryBusinessException.invalidRequest("分类ID必须大于0");
        }
    }
}
