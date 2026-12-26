package com.yxnp.service.impl;

import com.yxnp.dto.AuditSupplyRequest;
import com.yxnp.dto.SupplyInfoCreateRequest;
import com.yxnp.dto.SupplyInfoPageResponse;
import com.yxnp.dto.SupplyInfoResponse;
import com.yxnp.dto.SupplyInfoUpdateRequest;
import com.yxnp.dto.UpdateShelfStatusRequest;
import com.yxnp.dto.UpdateStockRequest;
import com.yxnp.entity.SupplyInfo;
import com.yxnp.entity.SysUser;
import com.yxnp.exception.SupplyInfoBusinessException;
import com.yxnp.mapper.SupplyInfoMapper;
import com.yxnp.mapper.SysUserMapper;
import com.yxnp.service.SupplyInfoService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collections;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 供应信息管理服务实现。
 *
 * 农户身份始终由当前登录用户 ID 重新查库确认；农户查询和修改都带 farmer_id 条件。
 * 发布后为待审核、默认未上架；修改后重新进入待审核并下架；审核同时保持下架，
 * 审核通过后由农户手动上架。库存修改不改变上下架状态。
 */
@Service
public class SupplyInfoServiceImpl implements SupplyInfoService {

    private static final int ROLE_FARMER = 1;

    private static final int ROLE_ADMIN = 3;

    private static final int STATUS_ENABLED = 1;

    private static final int AUDIT_PENDING = 0;

    private static final int AUDIT_APPROVED = 1;

    private static final int AUDIT_REJECTED = 2;

    private static final int SHELF_OFF = 0;

    private static final int SHELF_ON = 1;

    private static final int MAX_PAGE_SIZE = 50;

    private static final int MAX_PRODUCT_NAME_LENGTH = 100;

    private static final int MAX_UNIT_LENGTH = 20;

    private static final int MAX_ORIGIN_LENGTH = 100;

    private static final int MAX_IMAGE_URL_LENGTH = 255;

    private static final int MAX_DESCRIPTION_LENGTH = 2000;

    private static final int MAX_AUDIT_REMARK_LENGTH = 255;

    private static final String DEFAULT_UNIT = "斤";

    private static final BigDecimal MAX_PRICE = new BigDecimal("99999999.99");

    private static final BigDecimal MAX_STOCK = new BigDecimal("9999999999.99");

    private final SupplyInfoMapper supplyInfoMapper;

    private final SysUserMapper sysUserMapper;

    public SupplyInfoServiceImpl(SupplyInfoMapper supplyInfoMapper, SysUserMapper sysUserMapper) {
        this.supplyInfoMapper = supplyInfoMapper;
        this.sysUserMapper = sysUserMapper;
    }

    @Override
    @Transactional
    public SupplyInfoResponse createSupply(Long currentUserId, SupplyInfoCreateRequest request) {
        SysUser farmer = requireActiveRole(currentUserId, ROLE_FARMER);
        if (request == null) {
            throw SupplyInfoBusinessException.invalidRequest("请求体不能为空");
        }
        SupplyInfo input = validateContent(request.getCategoryId(), request.getProductName(),
                request.getDescription(), request.getPrice(), request.getUnit(),
                request.getOrigin(), request.getImageUrl());
        input.setStock(normalizeStock(request.getStock()));
        requireEnabledCategory(input.getCategoryId());

        input.setFarmerId(farmer.getId());
        input.setAuditStatus(AUDIT_PENDING);
        input.setAuditRemark(null);
        input.setShelfStatus(SHELF_OFF);
        if (supplyInfoMapper.insertSupplyInfo(input) != 1 || input.getId() == null) {
            throw new IllegalStateException("供应信息发布后未生成主键");
        }
        SupplyInfoResponse response = supplyInfoMapper.selectResponseById(input.getId());
        if (response == null) {
            throw new IllegalStateException("供应信息发布后回读失败");
        }
        return response;
    }

    @Override
    @Transactional
    public void deleteSupply(Long currentUserId, Long supplyId) {
        SysUser farmer = requireActiveRole(currentUserId, ROLE_FARMER);
        validateSupplyId(supplyId);
        SupplyInfo locked = supplyInfoMapper.selectByIdForUpdate(supplyId);
        if (locked == null) {
            throw SupplyInfoBusinessException.supplyNotFound();
        }
        if (!farmer.getId().equals(locked.getFarmerId())) {
            throw SupplyInfoBusinessException.accessDenied();
        }
        if (Integer.valueOf(SHELF_ON).equals(locked.getShelfStatus())) {
            throw SupplyInfoBusinessException.supplyOnShelf();
        }
        if (supplyInfoMapper.countOrderItemsBySupplyId(supplyId) > 0L
                || supplyInfoMapper.countVirtualOrdersBySupplyId(supplyId) > 0L
                || supplyInfoMapper.countConsultMessagesBySupplyId(supplyId) > 0L) {
            throw SupplyInfoBusinessException.supplyInUse();
        }
        try {
            if (supplyInfoMapper.deleteSupplyById(supplyId, farmer.getId()) != 1) {
                throw new IllegalStateException("供应信息删除失败");
            }
        } catch (DataIntegrityViolationException exception) {
            throw SupplyInfoBusinessException.supplyInUse();
        }
    }

    @Override
    public SupplyInfoPageResponse getFarmerSupplies(Long currentUserId, Integer auditStatus,
                                                     Integer shelfStatus, int page, int pageSize) {
        SysUser farmer = requireActiveRole(currentUserId, ROLE_FARMER);
        validateAuditStatusFilter(auditStatus);
        validateShelfStatusFilter(shelfStatus);
        long offset = validatePage(page, pageSize);
        long total = supplyInfoMapper.countFarmerSupplies(
                farmer.getId(), auditStatus, shelfStatus);
        if (total <= 0L || offset >= total) {
            return new SupplyInfoPageResponse(Collections.<SupplyInfoResponse>emptyList(),
                    total, page, pageSize);
        }
        List<SupplyInfoResponse> records = supplyInfoMapper.selectFarmerSupplies(
                farmer.getId(), auditStatus, shelfStatus, offset, pageSize);
        return new SupplyInfoPageResponse(records, total, page, pageSize);
    }

    @Override
    public SupplyInfoResponse getFarmerSupplyDetail(Long currentUserId, Long supplyId) {
        SysUser farmer = requireActiveRole(currentUserId, ROLE_FARMER);
        validateSupplyId(supplyId);
        SupplyInfoResponse response = supplyInfoMapper.selectResponseForFarmer(
                supplyId, farmer.getId());
        if (response != null) {
            return response;
        }
        if (supplyInfoMapper.selectById(supplyId) == null) {
            throw SupplyInfoBusinessException.supplyNotFound();
        }
        throw SupplyInfoBusinessException.accessDenied();
    }

    @Override
    @Transactional
    public SupplyInfoResponse updateSupply(Long currentUserId, Long supplyId,
                                           SupplyInfoUpdateRequest request) {
        SysUser farmer = requireActiveRole(currentUserId, ROLE_FARMER);
        validateSupplyId(supplyId);
        if (request == null) {
            throw SupplyInfoBusinessException.invalidRequest("请求体不能为空");
        }
        SupplyInfo input = validateContent(request.getCategoryId(), request.getProductName(),
                request.getDescription(), request.getPrice(), request.getUnit(),
                request.getOrigin(), request.getImageUrl());
        requireEnabledCategory(input.getCategoryId());

        SupplyInfo existing = supplyInfoMapper.selectByIdForUpdate(supplyId);
        if (existing == null) {
            throw SupplyInfoBusinessException.supplyNotFound();
        }
        if (!farmer.getId().equals(existing.getFarmerId())) {
            throw SupplyInfoBusinessException.accessDenied();
        }

        input.setId(supplyId);
        input.setFarmerId(farmer.getId());
        input.setShelfStatus(SHELF_OFF);
        if (supplyInfoMapper.updateSupplyInfo(input) != 1) {
            throw new IllegalStateException("供应信息修改失败");
        }
        SupplyInfoResponse response = supplyInfoMapper.selectResponseForFarmer(
                supplyId, farmer.getId());
        if (response == null) {
            throw new IllegalStateException("供应信息修改后回读失败");
        }
        return response;
    }

    @Override
    @Transactional
    public SupplyInfoResponse updateShelfStatus(Long currentUserId, Long supplyId,
                                               UpdateShelfStatusRequest request) {
        SysUser farmer = requireActiveRole(currentUserId, ROLE_FARMER);
        validateSupplyId(supplyId);
        if (request == null || request.getShelfStatus() == null
                || (request.getShelfStatus().intValue() != SHELF_OFF
                && request.getShelfStatus().intValue() != SHELF_ON)) {
            throw SupplyInfoBusinessException.invalidRequest("上下架状态只能是0或1");
        }

        SupplyInfo locked = supplyInfoMapper.selectByIdForUpdate(supplyId);
        if (locked == null) {
            throw SupplyInfoBusinessException.supplyNotFound();
        }
        if (!farmer.getId().equals(locked.getFarmerId())) {
            throw SupplyInfoBusinessException.accessDenied();
        }
        if (!Integer.valueOf(AUDIT_APPROVED).equals(locked.getAuditStatus())) {
            throw SupplyInfoBusinessException.notApproved();
        }
        if (supplyInfoMapper.updateShelfStatusForFarmer(
                supplyId, farmer.getId(), request.getShelfStatus()) != 1) {
            throw new IllegalStateException("供应信息上下架状态更新失败");
        }
        SupplyInfoResponse response = supplyInfoMapper.selectResponseForFarmer(
                supplyId, farmer.getId());
        if (response == null) {
            throw new IllegalStateException("供应信息上下架后回读失败");
        }
        return response;
    }

    @Override
    @Transactional
    public SupplyInfoResponse updateStock(Long currentUserId, Long supplyId,
                                          UpdateStockRequest request) {
        SysUser farmer = requireActiveRole(currentUserId, ROLE_FARMER);
        validateSupplyId(supplyId);
        if (request == null) {
            throw SupplyInfoBusinessException.invalidRequest("请求体不能为空");
        }
        BigDecimal stock = normalizeStock(request.getStock());

        SupplyInfo locked = supplyInfoMapper.selectByIdForUpdate(supplyId);
        if (locked == null) {
            throw SupplyInfoBusinessException.supplyNotFound();
        }
        if (!farmer.getId().equals(locked.getFarmerId())) {
            throw SupplyInfoBusinessException.accessDenied();
        }
        if (supplyInfoMapper.updateStockForFarmer(supplyId, farmer.getId(), stock) != 1) {
            throw new IllegalStateException("供应库存修改失败");
        }
        SupplyInfoResponse response = supplyInfoMapper.selectResponseForFarmer(
                supplyId, farmer.getId());
        if (response == null) {
            throw new IllegalStateException("供应库存修改后回读失败");
        }
        return response;
    }

    @Override
    public SupplyInfoPageResponse getPendingSupplies(Long currentAdminId, int page, int pageSize) {
        requireActiveRole(currentAdminId, ROLE_ADMIN);
        long offset = validatePage(page, pageSize);
        long total = supplyInfoMapper.countPendingSupplies();
        if (total <= 0L || offset >= total) {
            return new SupplyInfoPageResponse(Collections.<SupplyInfoResponse>emptyList(),
                    total, page, pageSize);
        }
        List<SupplyInfoResponse> records = supplyInfoMapper.selectPendingSupplies(offset, pageSize);
        return new SupplyInfoPageResponse(records, total, page, pageSize);
    }

    @Override
    public SupplyInfoResponse getAdminSupplyDetail(Long currentAdminId, Long supplyId) {
        requireActiveRole(currentAdminId, ROLE_ADMIN);
        validateSupplyId(supplyId);
        SupplyInfoResponse response = supplyInfoMapper.selectResponseById(supplyId);
        if (response == null) {
            throw SupplyInfoBusinessException.supplyNotFound();
        }
        return response;
    }

    @Override
    @Transactional
    public SupplyInfoResponse auditSupply(Long currentAdminId, Long supplyId,
                                          AuditSupplyRequest request) {
        requireActiveRole(currentAdminId, ROLE_ADMIN);
        validateSupplyId(supplyId);
        if (request == null || request.getAuditStatus() == null
                || (request.getAuditStatus().intValue() != AUDIT_APPROVED
                && request.getAuditStatus().intValue() != AUDIT_REJECTED)) {
            throw SupplyInfoBusinessException.invalidRequest("审核状态只能是通过(1)或驳回(2)");
        }
        String auditRemark = normalizeAuditRemark(request.getAuditRemark());
        if (request.getAuditStatus().intValue() == AUDIT_APPROVED) {
            auditRemark = null;
        }

        SupplyInfo locked = supplyInfoMapper.selectByIdForUpdate(supplyId);
        if (locked == null) {
            throw SupplyInfoBusinessException.supplyNotFound();
        }
        if (!Integer.valueOf(AUDIT_PENDING).equals(locked.getAuditStatus())) {
            throw SupplyInfoBusinessException.alreadyAudited();
        }
        if (supplyInfoMapper.auditPendingSupply(
                supplyId, request.getAuditStatus(), auditRemark) != 1) {
            throw new IllegalStateException("供应信息审核更新失败");
        }
        SupplyInfoResponse response = supplyInfoMapper.selectResponseById(supplyId);
        if (response == null) {
            throw new IllegalStateException("供应信息审核后回读失败");
        }
        return response;
    }

    private SysUser requireActiveRole(Long currentUserId, int role) {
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
        if (!Integer.valueOf(role).equals(user.getRole())) {
            throw SupplyInfoBusinessException.forbiddenRole();
        }
        return user;
    }

    private SupplyInfo validateContent(Long categoryId, String productName, String description,
                                        BigDecimal rawPrice, String unit, String origin,
                                        String imageUrl) {
        if (categoryId == null || categoryId.longValue() <= 0L) {
            throw SupplyInfoBusinessException.invalidRequest("分类ID必须为正整数");
        }
        return fillContent(new SupplyInfo(), categoryId, productName, description,
                rawPrice, unit, origin, imageUrl);
    }

    private SupplyInfo fillContent(SupplyInfo target, Long categoryId, String productName,
                                   String description, BigDecimal rawPrice, String unit,
                                   String origin, String imageUrl) {
        target.setCategoryId(categoryId);
        target.setProductName(requireText(productName, "商品名称", MAX_PRODUCT_NAME_LENGTH));
        target.setDescription(optionalText(description, "商品描述", MAX_DESCRIPTION_LENGTH));
        target.setPrice(normalizePrice(rawPrice));
        target.setUnit(normalizeUnit(unit));
        target.setOrigin(optionalText(origin, "产地", MAX_ORIGIN_LENGTH));
        target.setImageUrl(optionalText(imageUrl, "图片路径", MAX_IMAGE_URL_LENGTH));
        return target;
    }

    private void requireEnabledCategory(Long categoryId) {
        if (supplyInfoMapper.countEnabledCategory(categoryId) <= 0) {
            throw SupplyInfoBusinessException.categoryNotAvailable();
        }
    }

    private BigDecimal normalizePrice(BigDecimal rawPrice) {
        if (rawPrice == null) {
            throw SupplyInfoBusinessException.invalidRequest("价格不能为空");
        }
        if (rawPrice.signum() <= 0) {
            throw SupplyInfoBusinessException.invalidRequest("价格必须大于0");
        }
        BigDecimal normalized = rawPrice.stripTrailingZeros();
        if (normalized.scale() > 2) {
            throw SupplyInfoBusinessException.invalidRequest("价格最多保留两位小数");
        }
        if (normalized.compareTo(MAX_PRICE) > 0) {
            throw SupplyInfoBusinessException.invalidRequest("价格超出字段允许范围");
        }
        return normalized.setScale(2, RoundingMode.UNNECESSARY);
    }

    private BigDecimal normalizeStock(BigDecimal rawStock) {
        if (rawStock == null) {
            throw SupplyInfoBusinessException.invalidRequest("库存不能为空");
        }
        if (rawStock.signum() < 0) {
            throw SupplyInfoBusinessException.invalidRequest("库存不能为负数");
        }
        BigDecimal normalized = rawStock.stripTrailingZeros();
        if (normalized.scale() > 2) {
            throw SupplyInfoBusinessException.invalidRequest("库存最多保留两位小数");
        }
        if (normalized.compareTo(MAX_STOCK) > 0) {
            throw SupplyInfoBusinessException.invalidRequest("库存超出字段允许范围");
        }
        return normalized.setScale(2, RoundingMode.UNNECESSARY);
    }

    private String normalizeUnit(String unit) {
        if (unit == null || unit.trim().isEmpty()) {
            return DEFAULT_UNIT;
        }
        return requireText(unit, "单位", MAX_UNIT_LENGTH);
    }

    private String requireText(String value, String fieldName, int maxLength) {
        String normalized = value == null ? "" : value.trim();
        if (normalized.isEmpty()) {
            throw SupplyInfoBusinessException.invalidRequest(fieldName + "不能为空");
        }
        if (normalized.length() > maxLength) {
            throw SupplyInfoBusinessException.invalidRequest(
                    fieldName + "长度不能超过" + maxLength + "个字符");
        }
        return normalized;
    }

    private String optionalText(String value, String fieldName, int maxLength) {
        if (value == null) {
            return null;
        }
        String normalized = value.trim();
        if (normalized.isEmpty()) {
            return null;
        }
        if (normalized.length() > maxLength) {
            throw SupplyInfoBusinessException.invalidRequest(
                    fieldName + "长度不能超过" + maxLength + "个字符");
        }
        return normalized;
    }

    private String normalizeAuditRemark(String value) {
        return optionalText(value, "审核意见", MAX_AUDIT_REMARK_LENGTH);
    }

    private void validateSupplyId(Long supplyId) {
        if (supplyId == null || supplyId.longValue() <= 0L) {
            throw SupplyInfoBusinessException.invalidRequest("供应信息ID必须为正整数");
        }
    }

    private void validateAuditStatusFilter(Integer auditStatus) {
        if (auditStatus != null && auditStatus.intValue() != AUDIT_PENDING
                && auditStatus.intValue() != AUDIT_APPROVED
                && auditStatus.intValue() != AUDIT_REJECTED) {
            throw SupplyInfoBusinessException.invalidRequest("审核状态筛选值只能是0、1或2");
        }
    }

    private void validateShelfStatusFilter(Integer shelfStatus) {
        if (shelfStatus != null && shelfStatus.intValue() != SHELF_OFF
                && shelfStatus.intValue() != SHELF_ON) {
            throw SupplyInfoBusinessException.invalidRequest("上下架状态筛选值只能是0或1");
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
