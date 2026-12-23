package com.yxnp.controller;

import com.yxnp.common.ApiResponse;
import com.yxnp.dto.SupplyInfoPageResponse;
import com.yxnp.dto.SupplyInfoResponse;
import com.yxnp.security.AuthSessionConstants;
import com.yxnp.security.LoginUser;
import com.yxnp.security.RequireRole;
import com.yxnp.service.BuyerSupplyService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 采购商浏览供应信息接口，仅 Role=2 可访问。
 */
@RestController
@RequestMapping("/api/buyer/supplies")
public class BuyerSupplyController {

    private final BuyerSupplyService buyerSupplyService;

    public BuyerSupplyController(BuyerSupplyService buyerSupplyService) {
        this.buyerSupplyService = buyerSupplyService;
    }

    @GetMapping
    @RequireRole(2)
    public ResponseEntity<ApiResponse<SupplyInfoPageResponse>> getBuyerSupplies(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String sortPrice,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int pageSize) {
        SupplyInfoPageResponse result = buyerSupplyService.getBuyerSupplies(
                loginUser.getUserId(), keyword, categoryId, sortPrice, page, pageSize);
        return ResponseEntity.ok(ApiResponse.ok("采购商供应信息列表查询成功", result));
    }

    @GetMapping("/{supplyId}")
    @RequireRole(2)
    public ResponseEntity<ApiResponse<SupplyInfoResponse>> getBuyerSupplyDetail(
            @RequestAttribute(AuthSessionConstants.LOGIN_USER_ATTRIBUTE) LoginUser loginUser,
            @PathVariable Long supplyId) {
        SupplyInfoResponse result = buyerSupplyService.getBuyerSupplyDetail(
                loginUser.getUserId(), supplyId);
        return ResponseEntity.ok(ApiResponse.ok("采购商供应信息详情查询成功", result));
    }
}
