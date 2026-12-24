package com.yxnp.controller;

import com.yxnp.common.ApiResponse;
import com.yxnp.dto.CategoryResponse;
import com.yxnp.security.RequireRole;
import com.yxnp.service.ProductCategoryService;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 采购商、农户发布业务信息时使用的启用分类只读接口。
 */
@RestController
@RequestMapping("/api/categories")
public class CategoryOptionController {

    private final ProductCategoryService productCategoryService;

    public CategoryOptionController(ProductCategoryService productCategoryService) {
        this.productCategoryService = productCategoryService;
    }

    @GetMapping("/enabled")
    @RequireRole({1, 2})
    public ResponseEntity<ApiResponse<List<CategoryResponse>>> getEnabledCategories() {
        List<CategoryResponse> result = productCategoryService.getEnabledCategories();
        return ResponseEntity.ok(ApiResponse.ok("启用分类查询成功", result));
    }
}
