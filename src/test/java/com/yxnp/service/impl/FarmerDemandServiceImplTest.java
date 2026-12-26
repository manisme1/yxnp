package com.yxnp.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.yxnp.dto.DemandPageResponse;
import com.yxnp.dto.FarmerDemandResponse;
import com.yxnp.entity.PurchaseDemand;
import com.yxnp.exception.DemandBusinessException;
import com.yxnp.mapper.ProductCategoryMapper;
import com.yxnp.mapper.PurchaseDemandMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * 农户查看已审核采购需求的纯单元测试，不连接 MySQL。
 */
@ExtendWith(MockitoExtension.class)
class FarmerDemandServiceImplTest {

    @Mock
    private PurchaseDemandMapper purchaseDemandMapper;

    @Mock
    private ProductCategoryMapper productCategoryMapper;

    private PurchaseDemandServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new PurchaseDemandServiceImpl(purchaseDemandMapper, productCategoryMapper);
    }

    @Test
    void getFarmerDemandsNormalizesFiltersAndReturnsPagedApprovedRecords() {
        when(purchaseDemandMapper.countFarmerDemands("水果", 3L, "湛江")).thenReturn(12L);
        when(purchaseDemandMapper.selectFarmerDemands("水果", 3L, "湛江", 10L, 10))
                .thenReturn(Collections.singletonList(demand(31L, 4L)));

        DemandPageResponse<FarmerDemandResponse> page =
                service.getFarmerDemands("  水果  ", 3L, "  湛江  ", 2, 10);

        assertThat(page.getTotal()).isEqualTo(12L);
        assertThat(page.getPage()).isEqualTo(2);
        assertThat(page.getPageSize()).isEqualTo(10);
        assertThat(page.getTotalPages()).isEqualTo(2L);
        assertThat(page.getRecords()).hasSize(1);
        FarmerDemandResponse record = page.getRecords().get(0);
        assertThat(record.getId()).isEqualTo(31L);
        assertThat(record.getBuyerId()).isEqualTo(4L);
        assertThat(record.getTitle()).isEqualTo("采购徐闻菠萝");
        assertThat(record.getDescription()).isEqualTo("用于校内水果供应");
        assertThat(record.getQuantity()).isEqualByComparingTo("20.00");
        assertThat(record.getExpectedPrice()).isEqualByComparingTo("4.50");
        assertThat(record.getDeliveryAddress()).isEqualTo("广东省湛江市");
        assertThat(record.getDeadline()).isEqualTo(LocalDate.of(2027, 1, 10));
        verify(purchaseDemandMapper).countFarmerDemands("水果", 3L, "湛江");
        verify(purchaseDemandMapper).selectFarmerDemands("水果", 3L, "湛江", 10L, 10);
        verifyNoInteractions(productCategoryMapper);
    }

    @Test
    void getFarmerDemandsRejectsInvalidArgumentsBeforeQuerying() {
        DemandBusinessException pageZero = assertThrows(DemandBusinessException.class,
                () -> service.getFarmerDemands(null, null, null, 0, 10));
        assertThat(pageZero.getCode()).isEqualTo(DemandBusinessException.CODE_INVALID_REQUEST);

        DemandBusinessException sizeTooLarge = assertThrows(DemandBusinessException.class,
                () -> service.getFarmerDemands(null, null, null, 1, 51));
        assertThat(sizeTooLarge.getCode())
                .isEqualTo(DemandBusinessException.CODE_INVALID_REQUEST);

        DemandBusinessException badCategory = assertThrows(DemandBusinessException.class,
                () -> service.getFarmerDemands(null, 0L, null, 1, 10));
        assertThat(badCategory.getCode())
                .isEqualTo(DemandBusinessException.CODE_INVALID_REQUEST);

        verifyNoInteractions(purchaseDemandMapper, productCategoryMapper);
    }

    @Test
    void getFarmerDemandsReturnsEmptyPageWhenCountIsZero() {
        when(purchaseDemandMapper.countFarmerDemands(null, null, null)).thenReturn(0L);

        DemandPageResponse<FarmerDemandResponse> page =
                service.getFarmerDemands(null, null, null, 1, 10);

        assertThat(page.getRecords()).isEmpty();
        assertThat(page.getTotal()).isZero();
        assertThat(page.getTotalPages()).isZero();
        verify(purchaseDemandMapper).countFarmerDemands(null, null, null);
        verify(purchaseDemandMapper, never()).selectFarmerDemands(any(), any(), any(),
                anyLong(), anyInt());
    }

    @Test
    void getFarmerDemandsReturnsEmptyPageWhenOffsetIsBeyondTotal() {
        when(purchaseDemandMapper.countFarmerDemands("水果", null, null)).thenReturn(7L);

        DemandPageResponse<FarmerDemandResponse> page =
                service.getFarmerDemands("水果", null, null, 2, 10);

        assertThat(page.getRecords()).isEmpty();
        assertThat(page.getTotal()).isEqualTo(7L);
        assertThat(page.getPage()).isEqualTo(2);
        assertThat(page.getTotalPages()).isEqualTo(1L);
        verify(purchaseDemandMapper, never()).selectFarmerDemands(any(), any(), any(),
                anyLong(), anyInt());
    }

    @Test
    void getFarmerDemandDetailMapsOnlyBuyerSafeFields() {
        PurchaseDemand demand = demand(31L, 4L);
        demand.setAuditStatus(1);
        demand.setAuditRemark("内部审核备注");
        when(purchaseDemandMapper.selectFarmerDemandDetail(31L)).thenReturn(demand);

        FarmerDemandResponse result = service.getFarmerDemandDetail(31L);

        assertThat(result.getId()).isEqualTo(31L);
        assertThat(result.getBuyerId()).isEqualTo(4L);
        assertThat(result.getCategoryId()).isEqualTo(3L);
        assertThat(result.getTitle()).isEqualTo("采购徐闻菠萝");
        assertThat(result.getDescription()).isEqualTo("用于校内水果供应");
        assertThat(result.getCreateTime())
                .isEqualTo(LocalDateTime.of(2026, 12, 25, 10, 0));
        verify(purchaseDemandMapper).selectFarmerDemandDetail(31L);
        verifyNoInteractions(productCategoryMapper);
    }

    @Test
    void getFarmerDemandDetailRejectsMissingOrInvalidDemand() {
        when(purchaseDemandMapper.selectFarmerDemandDetail(999L)).thenReturn(null);

        DemandBusinessException missing = assertThrows(DemandBusinessException.class,
                () -> service.getFarmerDemandDetail(999L));
        assertThat(missing.getStatus().value()).isEqualTo(404);
        assertThat(missing.getCode()).isEqualTo(DemandBusinessException.CODE_DEMAND_NOT_FOUND);

        DemandBusinessException invalid = assertThrows(DemandBusinessException.class,
                () -> service.getFarmerDemandDetail(0L));
        assertThat(invalid.getCode()).isEqualTo(DemandBusinessException.CODE_INVALID_REQUEST);

        verify(purchaseDemandMapper).selectFarmerDemandDetail(999L);
        verify(purchaseDemandMapper, never()).selectFarmerDemandDetail(0L);
    }

    private PurchaseDemand demand(Long id, Long buyerId) {
        PurchaseDemand demand = new PurchaseDemand();
        demand.setId(id);
        demand.setBuyerId(buyerId);
        demand.setCategoryId(3L);
        demand.setTitle("采购徐闻菠萝");
        demand.setDescription("用于校内水果供应");
        demand.setQuantity(new BigDecimal("20.00"));
        demand.setExpectedPrice(new BigDecimal("4.50"));
        demand.setDeliveryAddress("广东省湛江市");
        demand.setDeadline(LocalDate.of(2027, 1, 10));
        demand.setAuditStatus(1);
        demand.setAuditRemark(null);
        demand.setCreateTime(LocalDateTime.of(2026, 12, 25, 10, 0));
        demand.setUpdateTime(LocalDateTime.of(2026, 12, 26, 10, 0));
        return demand;
    }
}
