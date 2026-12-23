package com.yxnp.service.impl;

import com.yxnp.dto.SupplyInfoPageResponse;
import com.yxnp.dto.SupplyInfoResponse;
import com.yxnp.entity.SysUser;
import com.yxnp.exception.SupplyInfoBusinessException;
import com.yxnp.mapper.SupplyInfoMapper;
import com.yxnp.mapper.SysUserMapper;
import com.yxnp.service.BuyerSupplyService;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;

/**
 * 采购商浏览供应信息。所有可见性规则都在 Mapper SQL 中执行。
 */
@Service
public class BuyerSupplyServiceImpl implements BuyerSupplyService {

    private static final int ROLE_BUYER = 2;

    private static final int STATUS_ENABLED = 1;

    private static final int MAX_PAGE_SIZE = 50;

    private static final int MAX_KEYWORD_LENGTH = 100;

    private final SupplyInfoMapper supplyInfoMapper;

    private final SysUserMapper sysUserMapper;

    public BuyerSupplyServiceImpl(SupplyInfoMapper supplyInfoMapper, SysUserMapper sysUserMapper) {
        this.supplyInfoMapper = supplyInfoMapper;
        this.sysUserMapper = sysUserMapper;
    }

    @Override
    public SupplyInfoPageResponse getBuyerSupplies(Long currentUserId, String keyword,
                                                    Long categoryId, String sortPrice,
                                                    int page, int pageSize) {
        requireActiveBuyer(currentUserId);
        String normalizedKeyword = normalizeKeyword(keyword);
        String normalizedSort = normalizeSortPrice(sortPrice);
        validateCategoryId(categoryId);
        long offset = validatePage(page, pageSize);
        long total = supplyInfoMapper.countBuyerSupplies(normalizedKeyword, categoryId);
        if (total <= 0L || offset >= total) {
            return new SupplyInfoPageResponse(Collections.<SupplyInfoResponse>emptyList(),
                    total, page, pageSize);
        }
        List<SupplyInfoResponse> records = supplyInfoMapper.selectBuyerSupplies(
                normalizedKeyword, categoryId, normalizedSort, offset, pageSize);
        return new SupplyInfoPageResponse(records, total, page, pageSize);
    }

    @Override
    public SupplyInfoResponse getBuyerSupplyDetail(Long currentUserId, Long supplyId) {
        requireActiveBuyer(currentUserId);
        if (supplyId == null || supplyId.longValue() <= 0L) {
            throw SupplyInfoBusinessException.invalidRequest("供应信息ID必须为正整数");
        }
        SupplyInfoResponse response = supplyInfoMapper.selectBuyerSupplyById(supplyId);
        if (response == null) {
            // 未审核、下架、农户/分类不可用和不存在返回同一错误，不泄露具体状态。
            throw SupplyInfoBusinessException.supplyNotFound();
        }
        return response;
    }

    private SysUser requireActiveBuyer(Long currentUserId) {
        if (currentUserId == null) {
            throw SupplyInfoBusinessException.unauthorized();
        }
        SysUser user = sysUserMapper.selectCurrentUserById(currentUserId);
        if (user == null) {
            throw SupplyInfoBusinessException.unauthorized();
        }
        if (!Integer.valueOf(STATUS_ENABLED).equals(user.getStatus())) {
            throw SupplyInfoBusinessException.accountDisabled();
        }
        if (!Integer.valueOf(ROLE_BUYER).equals(user.getRole())) {
            throw SupplyInfoBusinessException.forbiddenRole();
        }
        return user;
    }

    private String normalizeKeyword(String keyword) {
        if (keyword == null) {
            return null;
        }
        String normalized = keyword.trim();
        if (normalized.isEmpty()) {
            return null;
        }
        if (normalized.length() > MAX_KEYWORD_LENGTH) {
            throw SupplyInfoBusinessException.invalidRequest("商品名称关键词长度不能超过100个字符");
        }
        return normalized;
    }

    private String normalizeSortPrice(String sortPrice) {
        if (sortPrice == null) {
            return null;
        }
        String normalized = sortPrice.trim().toLowerCase(Locale.ROOT);
        if (normalized.isEmpty()) {
            return null;
        }
        if (!"asc".equals(normalized) && !"desc".equals(normalized)) {
            throw SupplyInfoBusinessException.invalidRequest("价格排序参数只能是asc或desc");
        }
        return normalized;
    }

    private void validateCategoryId(Long categoryId) {
        if (categoryId == null) {
            return;
        }
        if (categoryId.longValue() <= 0L) {
            throw SupplyInfoBusinessException.invalidRequest("分类ID必须为正整数");
        }
        if (supplyInfoMapper.countEnabledCategory(categoryId) <= 0) {
            throw SupplyInfoBusinessException.categoryNotAvailable();
        }
    }

    private long validatePage(int page, int pageSize) {
        if (page < 1) {
            throw SupplyInfoBusinessException.invalidRequest("页码必须大于等于1");
        }
        if (pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            throw SupplyInfoBusinessException.invalidRequest("每页条数必须在1到50之间");
        }
        return ((long) page - 1L) * (long) pageSize;
    }
}
