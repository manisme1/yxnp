package com.yxnp.controller;

import com.yxnp.common.ApiResponse;
import com.yxnp.dto.CategoryCreateRequest;
import com.yxnp.dto.CategoryResponse;
import com.yxnp.dto.CategoryStatusRequest;
import com.yxnp.dto.CategoryUpdateRequest;
import com.yxnp.log.OperationLog;
import com.yxnp.security.RequireRole;
import com.yxnp.service.ProductCategoryService;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理员分类管理接口，仅管理员 Role=3 可访问。
 */
@RestController
@RequestMapping("/api/admin/categories")
@RequireRole(3)
public class AdminCategoryController {

    private final ProductCategoryService productCategoryService;

    public AdminCategoryController(ProductCategoryService productCategoryService) {
        this.productCategoryService = productCategoryService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<CategoryResponse>>> getCategories() {
        List<CategoryResponse> result = productCategoryService.getCategories();
        return ResponseEntity.ok(ApiResponse.ok("分类列表查询成功", result));
    }

    @PostMapping
    @OperationLog(operationType = "CATEGORY_CREATE", description = "创建农产品分类")
    public ResponseEntity<ApiResponse<CategoryResponse>> createCategory(
            @RequestBody CategoryCreateRequest request) {
        CategoryResponse result = productCategoryService.createCategory(request);
        return ResponseEntity.ok(ApiResponse.ok("分类创建成功", result));
    }

    @PutMapping("/{id}")
    @OperationLog(operationType = "CATEGORY_UPDATE", description = "修改农产品分类")
    public ResponseEntity<ApiResponse<CategoryResponse>> updateCategory(
            @PathVariable Long id,
            @RequestBody CategoryUpdateRequest request) {
        CategoryResponse result = productCategoryService.updateCategory(id, request);
        return ResponseEntity.ok(ApiResponse.ok("分类修改成功", result));
    }

    @PatchMapping("/{id}/status")
    @OperationLog(operationType = "CATEGORY_STATUS_CHANGE", description = "修改农产品分类状态")
    public ResponseEntity<ApiResponse<CategoryResponse>> updateCategoryStatus(
            @PathVariable Long id,
            @RequestBody CategoryStatusRequest request) {
        CategoryResponse result = productCategoryService.updateCategoryStatus(id, request);
        return ResponseEntity.ok(ApiResponse.ok("分类状态更新成功", result));
    }
}
