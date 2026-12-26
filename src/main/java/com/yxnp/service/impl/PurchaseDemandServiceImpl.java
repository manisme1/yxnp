package com.yxnp.service.impl;

import com.yxnp.dto.DemandAuditRequest;
import com.yxnp.dto.DemandCreateRequest;
import com.yxnp.dto.DemandPageResponse;
import com.yxnp.dto.DemandResponse;
import com.yxnp.dto.DemandUpdateRequest;
import com.yxnp.dto.FarmerDemandResponse;
import com.yxnp.entity.ProductCategory;
import com.yxnp.entity.PurchaseDemand;
import com.yxnp.exception.DemandBusinessException;
import com.yxnp.mapper.ProductCategoryMapper;
import com.yxnp.mapper.PurchaseDemandMapper;
import com.yxnp.service.PurchaseDemandService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 采购需求服务实现。采购商身份只来自当前登录用户，审核状态只由服务端维护。
 */
@Service
public class PurchaseDemandServiceImpl implements PurchaseDemandService {

    private static final int MAX_PAGE_SIZE = 50;

    private static final int STATUS_PENDING = 0;

    private static final int STATUS_APPROVED = 1;

    private static final int STATUS_REJECTED = 2;

    private static final int CATEGORY_ENABLED = 1;

    private static final int MAX_TITLE_LENGTH = 100;

    private static final int MAX_ADDRESS_LENGTH = 255;

    private static final int MAX_AUDIT_REMARK_LENGTH = 255;

    private static final BigDecimal MAX_QUANTITY = new BigDecimal("9999999999.99");

    private static final BigDecimal MAX_EXPECTED_PRICE = new BigDecimal("99999999.99");

    private final PurchaseDemandMapper purchaseDemandMapper;

    private final ProductCategoryMapper productCategoryMapper;

    public PurchaseDemandServiceImpl(PurchaseDemandMapper purchaseDemandMapper,
                                     ProductCategoryMapper productCategoryMapper) {
        this.purchaseDemandMapper = purchaseDemandMapper;
        this.productCategoryMapper = productCategoryMapper;
    }

    @Override
    @Transactional
    public DemandResponse createDemand(Long buyerId, DemandCreateRequest request) {
        validateBuyerId(buyerId);
        if (request == null) {
            throw DemandBusinessException.invalidRequest("采购需求请求不能为空");
        }
        PurchaseDemand demand = new PurchaseDemand();
        demand.setBuyerId(buyerId);
        fillDemand(demand, request.getCategoryId(), request.getTitle(),
                request.getDescription(), request.getQuantity(), request.getExpectedPrice(),
                request.getDeliveryAddress(), request.getDeadline());
        demand.setAuditStatus(STATUS_PENDING);
        demand.setAuditRemark(null);
        int inserted = purchaseDemandMapper.insertDemand(demand);
        if (inserted != 1 || demand.getId() == null) {
            throw new IllegalStateException("采购需求新增失败");
        }
        PurchaseDemand saved = purchaseDemandMapper.selectDemandById(demand.getId());
        if (saved == null) {
            throw new IllegalStateException("采购需求新增后查询失败");
        }
        return DemandResponse.from(saved);
    }

    @Override
    public DemandPageResponse getBuyerDemands(Long buyerId, Integer auditStatus,
                                              int page, int pageSize) {
        validateBuyerId(buyerId);
        validatePage(page, pageSize);
        validateAuditStatusFilter(auditStatus);
        long total = purchaseDemandMapper.countBuyerDemands(buyerId, auditStatus);
        if (total <= 0L) {
            return emptyPage(page, pageSize, total);
        }
        long offset = (long) (page - 1) * pageSize;
        if (offset >= total) {
            return emptyPage(page, pageSize, total);
        }
        List<PurchaseDemand> demands = purchaseDemandMapper.selectBuyerDemands(
                buyerId, auditStatus, offset, pageSize);
        return toPage(demands, total, page, pageSize);
    }

    @Override
    public DemandResponse getBuyerDemandDetail(Long buyerId, Long demandId) {
        validateBuyerId(buyerId);
        validateDemandId(demandId);
        PurchaseDemand demand = purchaseDemandMapper.selectDemandByIdAndBuyerId(
                demandId, buyerId);
        if (demand == null) {
            throw DemandBusinessException.demandNotFound();
        }
        return DemandResponse.from(demand);
    }

    @Override
    @Transactional
    public DemandResponse updateDemand(Long buyerId, Long demandId,
                                       DemandUpdateRequest request) {
        validateBuyerId(buyerId);
        validateDemandId(demandId);
        if (request == null) {
            throw DemandBusinessException.invalidRequest("采购需求请求不能为空");
        }
        PurchaseDemand existing = purchaseDemandMapper.selectDemandByIdAndBuyerId(
                demandId, buyerId);
        if (existing == null) {
            throw DemandBusinessException.demandNotFound();
        }
        if (!Integer.valueOf(STATUS_PENDING).equals(existing.getAuditStatus())) {
            throw DemandBusinessException.demandNotEditable();
        }
        PurchaseDemand update = new PurchaseDemand();
        update.setId(demandId);
        update.setBuyerId(buyerId);
        fillDemand(update, request.getCategoryId(), request.getTitle(),
                request.getDescription(), request.getQuantity(), request.getExpectedPrice(),
                request.getDeliveryAddress(), request.getDeadline());
        int updated = purchaseDemandMapper.updateDemand(update);
        if (updated != 1) {
            PurchaseDemand latest = purchaseDemandMapper.selectDemandByIdAndBuyerId(
                    demandId, buyerId);
            if (latest == null) {
                throw DemandBusinessException.demandNotFound();
            }
            throw DemandBusinessException.demandNotEditable();
        }
        PurchaseDemand saved = purchaseDemandMapper.selectDemandByIdAndBuyerId(
                demandId, buyerId);
        if (saved == null) {
            throw DemandBusinessException.demandNotFound();
        }
        return DemandResponse.from(saved);
    }

    @Override
    @Transactional
    public void deleteDemand(Long buyerId, Long demandId) {
        validateBuyerId(buyerId);
        validateDemandId(demandId);
        int deleted = purchaseDemandMapper.deleteOwnedDemand(demandId, buyerId);
        if (deleted == 1) {
            return;
        }
        throw DemandBusinessException.demandNotFound();
    }

    @Override
    public long getBuyerApprovedUnreadCount(Long buyerId) {
        validateBuyerId(buyerId);
        return purchaseDemandMapper.countBuyerApprovedUnread(buyerId);
    }

    @Override
    public void markBuyerApprovedUnreadAsRead(Long buyerId) {
        validateBuyerId(buyerId);
        purchaseDemandMapper.markBuyerApprovedUnreadAsRead(buyerId);
    }

    @Override
    public DemandPageResponse getAdminDemands(Integer auditStatus, Long categoryId,
                                              int page, int pageSize) {
        validatePage(page, pageSize);
        validateAuditStatusFilter(auditStatus);
        if (categoryId != null && categoryId.longValue() <= 0L) {
            throw DemandBusinessException.invalidRequest("分类ID必须大于0");
        }
        long total = purchaseDemandMapper.countAdminDemands(auditStatus, categoryId);
        if (total <= 0L) {
            return emptyPage(page, pageSize, total);
        }
        long offset = (long) (page - 1) * pageSize;
        if (offset >= total) {
            return emptyPage(page, pageSize, total);
        }
        List<PurchaseDemand> demands = purchaseDemandMapper.selectAdminDemands(
                auditStatus, categoryId, offset, pageSize);
        return toPage(demands, total, page, pageSize);
    }

    @Override
    public DemandResponse getAdminDemandDetail(Long demandId) {
        validateDemandId(demandId);
        PurchaseDemand demand = purchaseDemandMapper.selectDemandById(demandId);
        if (demand == null) {
            throw DemandBusinessException.demandNotFound();
        }
        return DemandResponse.from(demand);
    }

    @Override
    @Transactional
    public DemandResponse auditDemand(Long demandId, DemandAuditRequest request) {
        validateDemandId(demandId);
        if (request == null) {
            throw DemandBusinessException.invalidRequest("审核采购需求请求不能为空");
        }
        Integer auditStatus = request.getAuditStatus();
        if (auditStatus == null || (auditStatus.intValue() != STATUS_APPROVED
                && auditStatus.intValue() != STATUS_REJECTED)) {
            throw DemandBusinessException.invalidRequest("审核状态只能是1或2");
        }
        String auditRemark = null;
        if (auditStatus.intValue() == STATUS_REJECTED) {
            if (request.getAuditRemark() == null
                    || request.getAuditRemark().trim().isEmpty()) {
                throw DemandBusinessException.auditRemarkRequired();
            }
            auditRemark = request.getAuditRemark().trim();
            if (auditRemark.length() > MAX_AUDIT_REMARK_LENGTH) {
                throw DemandBusinessException.invalidRequest("审核备注长度不能超过255");
            }
        }
        PurchaseDemand existing = purchaseDemandMapper.selectDemandById(demandId);
        if (existing == null) {
            throw DemandBusinessException.demandNotFound();
        }
        if (!Integer.valueOf(STATUS_PENDING).equals(existing.getAuditStatus())) {
            throw DemandBusinessException.demandAlreadyAudited();
        }
        int updated = purchaseDemandMapper.auditDemand(demandId, auditStatus, auditRemark,
                auditStatus.intValue() == STATUS_APPROVED ? 1 : 0);
        if (updated != 1) {
            PurchaseDemand latest = purchaseDemandMapper.selectDemandById(demandId);
            if (latest == null) {
                throw DemandBusinessException.demandNotFound();
            }
            throw DemandBusinessException.demandAlreadyAudited();
        }
        PurchaseDemand saved = purchaseDemandMapper.selectDemandById(demandId);
        if (saved == null) {
            throw DemandBusinessException.demandNotFound();
        }
        return DemandResponse.from(saved);
    }

    @Override
    public DemandPageResponse<FarmerDemandResponse> getFarmerDemands(
            String keyword, Long categoryId, String region, int page, int pageSize) {
        validatePage(page, pageSize);
        if (categoryId != null && categoryId.longValue() <= 0L) {
            throw DemandBusinessException.invalidRequest("分类ID必须大于0");
        }
        String normalizedKeyword = normalizeOptional(keyword);
        String normalizedRegion = normalizeOptional(region);
        long total = purchaseDemandMapper.countFarmerDemands(
                normalizedKeyword, categoryId, normalizedRegion);
        if (total <= 0L) {
            return emptyFarmerPage(page, pageSize, total);
        }
        long offset = (long) (page - 1) * pageSize;
        if (offset >= total) {
            return emptyFarmerPage(page, pageSize, total);
        }
        List<PurchaseDemand> demands = purchaseDemandMapper.selectFarmerDemands(
                normalizedKeyword, categoryId, normalizedRegion, offset, pageSize);
        return toFarmerPage(demands, total, page, pageSize);
    }

    @Override
    public FarmerDemandResponse getFarmerDemandDetail(Long demandId) {
        validateDemandId(demandId);
        PurchaseDemand demand = purchaseDemandMapper.selectFarmerDemandDetail(demandId);
        if (demand == null) {
            throw DemandBusinessException.demandNotFound();
        }
        return FarmerDemandResponse.from(demand);
    }

    private void fillDemand(PurchaseDemand demand, Long categoryId, String title,
                            String description, BigDecimal quantity, BigDecimal expectedPrice,
                            String deliveryAddress, LocalDate deadline) {
        validateEnabledCategory(categoryId);
        demand.setCategoryId(categoryId);
        demand.setTitle(normalizeTitle(title));
        demand.setDescription(normalizeOptional(description));
        demand.setQuantity(validateQuantity(quantity));
        demand.setExpectedPrice(validateExpectedPrice(expectedPrice));
        demand.setDeliveryAddress(validateDeliveryAddress(deliveryAddress));
        demand.setDeadline(deadline);
    }

    private void validateEnabledCategory(Long categoryId) {
        if (categoryId == null || categoryId.longValue() <= 0L) {
            throw DemandBusinessException.invalidCategory("采购分类ID必须大于0");
        }
        ProductCategory category = productCategoryMapper.selectCategoryById(categoryId);
        if (category == null || !Integer.valueOf(CATEGORY_ENABLED).equals(category.getStatus())) {
            throw DemandBusinessException.invalidCategory("采购分类不存在或已停用");
        }
    }

    private String normalizeTitle(String title) {
        if (title == null || title.trim().isEmpty()) {
            throw DemandBusinessException.invalidTitle("需求标题不能为空");
        }
        String normalized = title.trim();
        if (normalized.length() > MAX_TITLE_LENGTH) {
            throw DemandBusinessException.invalidTitle("需求标题长度不能超过100");
        }
        return normalized;
    }

    private String validateDeliveryAddress(String deliveryAddress) {
        String normalized = normalizeOptional(deliveryAddress);
        if (normalized != null && normalized.length() > MAX_ADDRESS_LENGTH) {
            throw DemandBusinessException.invalidRequest("交付地址长度不能超过255");
        }
        return normalized;
    }

    private String normalizeOptional(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.trim();
        return normalized.isEmpty() ? null : normalized;
    }

    private BigDecimal validateQuantity(BigDecimal quantity) {
        if (quantity == null) {
            throw DemandBusinessException.invalidQuantity("采购数量不能为空");
        }
        if (quantity.compareTo(BigDecimal.ZERO) <= 0) {
            throw DemandBusinessException.invalidQuantity("采购数量必须大于0");
        }
        if (quantity.stripTrailingZeros().scale() > 2) {
            throw DemandBusinessException.invalidQuantity("采购数量最多保留两位小数");
        }
        if (quantity.compareTo(MAX_QUANTITY) > 0) {
            throw DemandBusinessException.invalidQuantity("采购数量超出允许范围");
        }
        return quantity;
    }

    private BigDecimal validateExpectedPrice(BigDecimal expectedPrice) {
        if (expectedPrice == null) {
            return null;
        }
        if (expectedPrice.compareTo(BigDecimal.ZERO) <= 0) {
            throw DemandBusinessException.invalidPrice("期望价格必须大于0");
        }
        if (expectedPrice.stripTrailingZeros().scale() > 2) {
            throw DemandBusinessException.invalidPrice("期望价格最多保留两位小数");
        }
        if (expectedPrice.compareTo(MAX_EXPECTED_PRICE) > 0) {
            throw DemandBusinessException.invalidPrice("期望价格超出允许范围");
        }
        return expectedPrice;
    }

    private void validateBuyerId(Long buyerId) {
        if (buyerId == null || buyerId.longValue() <= 0L) {
            throw DemandBusinessException.invalidRequest("采购商ID必须大于0");
        }
    }

    private void validateDemandId(Long demandId) {
        if (demandId == null || demandId.longValue() <= 0L) {
            throw DemandBusinessException.invalidRequest("采购需求ID必须大于0");
        }
    }

    private void validatePage(int page, int pageSize) {
        if (page < 1) {
            throw DemandBusinessException.invalidRequest("页码必须大于等于1");
        }
        if (pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            throw DemandBusinessException.invalidRequest("每页条数必须在1到50之间");
        }
    }

    private void validateAuditStatusFilter(Integer auditStatus) {
        if (auditStatus != null && auditStatus.intValue() != STATUS_PENDING
                && auditStatus.intValue() != STATUS_APPROVED
                && auditStatus.intValue() != STATUS_REJECTED) {
            throw DemandBusinessException.invalidRequest("审核状态只能是0、1或2");
        }
    }

    private DemandPageResponse<DemandResponse> toPage(List<PurchaseDemand> demands, long total,
                                                      int page, int pageSize) {
        List<DemandResponse> records = demands == null
                ? Collections.<DemandResponse>emptyList()
                : new ArrayList<DemandResponse>(demands.size());
        if (demands != null) {
            for (PurchaseDemand demand : demands) {
                records.add(DemandResponse.from(demand));
            }
        }
        return new DemandPageResponse<DemandResponse>(records, total, page, pageSize);
    }

    private DemandPageResponse<DemandResponse> emptyPage(int page, int pageSize, long total) {
        return new DemandPageResponse<DemandResponse>(Collections.<DemandResponse>emptyList(), total,
                page, pageSize);
    }

    private DemandPageResponse<FarmerDemandResponse> toFarmerPage(
            List<PurchaseDemand> demands, long total, int page, int pageSize) {
        List<FarmerDemandResponse> records = new ArrayList<FarmerDemandResponse>();
        if (demands != null) {
            for (PurchaseDemand demand : demands) {
                records.add(FarmerDemandResponse.from(demand));
            }
        }
        return new DemandPageResponse<FarmerDemandResponse>(records, total, page, pageSize);
    }

    private DemandPageResponse<FarmerDemandResponse> emptyFarmerPage(
            int page, int pageSize, long total) {
        return new DemandPageResponse<FarmerDemandResponse>(
                Collections.<FarmerDemandResponse>emptyList(), total, page, pageSize);
    }
}
