package com.yxnp.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.yxnp.dto.DemandAuditRequest;
import com.yxnp.dto.DemandCreateRequest;
import com.yxnp.dto.DemandPageResponse;
import com.yxnp.dto.DemandResponse;
import com.yxnp.dto.DemandUpdateRequest;
import com.yxnp.entity.ProductCategory;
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
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.annotation.Transactional;

/**
 * 采购需求服务纯单元测试：Mockito 模拟 Mapper，不连接 MySQL。
 */
@ExtendWith(MockitoExtension.class)
class PurchaseDemandServiceImplTest {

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
    void createDemandUsesLoginBuyerAndServerControlledAuditFields() {
        when(productCategoryMapper.selectCategoryById(1L))
                .thenReturn(category(1L, 1));
        when(purchaseDemandMapper.insertDemand(any(PurchaseDemand.class)))
                .thenAnswer(invocation -> {
                    PurchaseDemand inserted = invocation.getArgument(0);
                    inserted.setId(101L);
                    return 1;
                });
        PurchaseDemand saved = demand(101L, 5L, 0);
        saved.setCategoryId(1L);
        saved.setTitle("新鲜柑橘采购");
        saved.setDescription("用于校内食堂");
        saved.setQuantity(new BigDecimal("5.00"));
        saved.setExpectedPrice(new BigDecimal("2.80"));
        saved.setDeliveryAddress("广州市天河区");
        saved.setDeadline(LocalDate.of(2027, 1, 10));
        saved.setCreateTime(LocalDateTime.of(2026, 12, 23, 20, 0, 0));
        saved.setUpdateTime(LocalDateTime.of(2026, 12, 23, 20, 0, 0));
        when(purchaseDemandMapper.selectDemandById(101L)).thenReturn(saved);
        DemandCreateRequest request = createRequest();
        request.setTitle("  新鲜柑橘采购  ");
        request.setDescription("  用于校内食堂  ");
        request.setDeliveryAddress("  广州市天河区  ");

        DemandResponse result = service.createDemand(5L, request);

        assertThat(result.getId()).isEqualTo(101L);
        assertThat(result.getBuyerId()).isEqualTo(5L);
        assertThat(result.getAuditStatus()).isEqualTo(0);
        assertThat(result.getAuditRemark()).isNull();
        assertThat(result.getTitle()).isEqualTo("新鲜柑橘采购");
        assertThat(result.getDescription()).isEqualTo("用于校内食堂");
        assertThat(result.getDeliveryAddress()).isEqualTo("广州市天河区");

        ArgumentCaptor<PurchaseDemand> captor = ArgumentCaptor.forClass(PurchaseDemand.class);
        verify(purchaseDemandMapper).insertDemand(captor.capture());
        PurchaseDemand inserted = captor.getValue();
        assertThat(inserted.getBuyerId()).isEqualTo(5L);
        assertThat(inserted.getCategoryId()).isEqualTo(1L);
        assertThat(inserted.getAuditStatus()).isEqualTo(0);
        assertThat(inserted.getAuditRemark()).isNull();
        assertThat(inserted.getTitle()).isEqualTo("新鲜柑橘采购");
        assertThat(inserted.getDescription()).isEqualTo("用于校内食堂");
        assertThat(inserted.getDeliveryAddress()).isEqualTo("广州市天河区");
        assertThat(inserted.getCreateTime()).isNull();
        assertThat(inserted.getUpdateTime()).isNull();
    }

    @Test
    void createDemandAllowsNullOptionalFields() {
        when(productCategoryMapper.selectCategoryById(1L))
                .thenReturn(category(1L, 1));
        when(purchaseDemandMapper.insertDemand(any(PurchaseDemand.class)))
                .thenAnswer(invocation -> {
                    PurchaseDemand inserted = invocation.getArgument(0);
                    inserted.setId(102L);
                    return 1;
                });
        PurchaseDemand saved = demand(102L, 5L, 0);
        saved.setCategoryId(1L);
        saved.setTitle("只采购水果");
        saved.setQuantity(new BigDecimal("2.00"));
        saved.setExpectedPrice(null);
        saved.setDeliveryAddress(null);
        saved.setDeadline(null);
        saved.setDescription(null);
        when(purchaseDemandMapper.selectDemandById(102L)).thenReturn(saved);
        DemandCreateRequest request = new DemandCreateRequest();
        request.setCategoryId(1L);
        request.setTitle("  只采购水果  ");
        request.setQuantity(new BigDecimal("2.00"));
        request.setDescription("   ");

        DemandResponse result = service.createDemand(5L, request);

        assertThat(result.getExpectedPrice()).isNull();
        assertThat(result.getDeliveryAddress()).isNull();
        assertThat(result.getDeadline()).isNull();
        ArgumentCaptor<PurchaseDemand> captor = ArgumentCaptor.forClass(PurchaseDemand.class);
        verify(purchaseDemandMapper).insertDemand(captor.capture());
        assertThat(captor.getValue().getDescription()).isNull();
    }

    @Test
    void createDemandRejectsMissingCategoryBeforeInsert() {
        DemandCreateRequest request = createRequest();

        DemandBusinessException ex = assertThrows(DemandBusinessException.class,
                () -> service.createDemand(5L, request));

        assertThat(ex.getCode()).isEqualTo(DemandBusinessException.CODE_INVALID_DEMAND_CATEGORY);
        verifyNoInteractions(purchaseDemandMapper);
    }

    @Test
    void createDemandRejectsDisabledCategoryBeforeInsert() {
        when(productCategoryMapper.selectCategoryById(1L))
                .thenReturn(category(1L, 0));

        DemandBusinessException ex = assertThrows(DemandBusinessException.class,
                () -> service.createDemand(5L, createRequest()));

        assertThat(ex.getCode()).isEqualTo(DemandBusinessException.CODE_INVALID_DEMAND_CATEGORY);
        verify(purchaseDemandMapper, never()).insertDemand(any(PurchaseDemand.class));
    }

    @Test
    void createDemandRejectsMissingTitleAndTooLongTitle() {
        when(productCategoryMapper.selectCategoryById(1L))
                .thenReturn(category(1L, 1));

        DemandCreateRequest blank = createRequest();
        blank.setTitle("   ");
        DemandBusinessException blankEx = assertThrows(DemandBusinessException.class,
                () -> service.createDemand(5L, blank));
        assertThat(blankEx.getCode())
                .isEqualTo(DemandBusinessException.CODE_INVALID_DEMAND_TITLE);
        assertThat(blankEx.getMessage()).isEqualTo("需求标题不能为空");

        DemandCreateRequest tooLong = createRequest();
        tooLong.setTitle(repeat('需', 101));
        DemandBusinessException longEx = assertThrows(DemandBusinessException.class,
                () -> service.createDemand(5L, tooLong));
        assertThat(longEx.getCode())
                .isEqualTo(DemandBusinessException.CODE_INVALID_DEMAND_TITLE);
        assertThat(longEx.getMessage()).isEqualTo("需求标题长度不能超过100");
        verify(purchaseDemandMapper, never()).insertDemand(any(PurchaseDemand.class));
    }

    @Test
    void createDemandRejectsInvalidQuantityAndPriceValues() {
        when(productCategoryMapper.selectCategoryById(1L))
                .thenReturn(category(1L, 1));
        BigDecimal[] invalidQuantities = new BigDecimal[]{
                null, BigDecimal.ZERO, new BigDecimal("-1"), new BigDecimal("1.234"),
                new BigDecimal("10000000000.00")
        };
        for (BigDecimal value : invalidQuantities) {
            DemandCreateRequest request = createRequest();
            request.setQuantity(value);
            DemandBusinessException ex = assertThrows(DemandBusinessException.class,
                    () -> service.createDemand(5L, request));
            assertThat(ex.getCode())
                    .isEqualTo(DemandBusinessException.CODE_INVALID_DEMAND_QUANTITY);
        }

        BigDecimal[] invalidPrices = new BigDecimal[]{
                BigDecimal.ZERO, new BigDecimal("-1"), new BigDecimal("1.234"),
                new BigDecimal("100000000.00")
        };
        for (BigDecimal value : invalidPrices) {
            DemandCreateRequest request = createRequest();
            request.setExpectedPrice(value);
            DemandBusinessException ex = assertThrows(DemandBusinessException.class,
                    () -> service.createDemand(5L, request));
            assertThat(ex.getCode())
                    .isEqualTo(DemandBusinessException.CODE_INVALID_DEMAND_PRICE);
        }
        verify(purchaseDemandMapper, never()).insertDemand(any(PurchaseDemand.class));
    }

    @Test
    void createDemandRejectsDeliveryAddressLongerThan255Characters() {
        when(productCategoryMapper.selectCategoryById(1L))
                .thenReturn(category(1L, 1));
        DemandCreateRequest request = createRequest();
        request.setDeliveryAddress(repeat('址', 256));

        DemandBusinessException ex = assertThrows(DemandBusinessException.class,
                () -> service.createDemand(5L, request));

        assertThat(ex.getCode()).isEqualTo(DemandBusinessException.CODE_INVALID_REQUEST);
        assertThat(ex.getMessage()).isEqualTo("交付地址长度不能超过255");
    }

    @Test
    void createDemandRejectsNullRequestAndInvalidBuyer() {
        DemandBusinessException nullEx = assertThrows(DemandBusinessException.class,
                () -> service.createDemand(5L, null));
        assertThat(nullEx.getCode()).isEqualTo(DemandBusinessException.CODE_INVALID_REQUEST);
        DemandBusinessException buyerEx = assertThrows(DemandBusinessException.class,
                () -> service.createDemand(null, createRequest()));
        assertThat(buyerEx.getCode()).isEqualTo(DemandBusinessException.CODE_INVALID_REQUEST);
        verifyNoInteractions(purchaseDemandMapper, productCategoryMapper);
    }

    @Test
    void buyerListUsesBuyerFilterAndPagination() {
        when(purchaseDemandMapper.countBuyerDemands(5L, 0)).thenReturn(12L);
        PurchaseDemand first = demand(11L, 5L, 0);
        when(purchaseDemandMapper.selectBuyerDemands(5L, 0, 10L, 10))
                .thenReturn(Collections.singletonList(first));

        DemandPageResponse<DemandResponse> result = service.getBuyerDemands(5L, 0, 2, 10);

        assertThat(result.getPage()).isEqualTo(2);
        assertThat(result.getPageSize()).isEqualTo(10);
        assertThat(result.getTotal()).isEqualTo(12L);
        assertThat(result.getTotalPages()).isEqualTo(2L);
        assertThat(result.getRecords()).extracting(DemandResponse::getId).containsExactly(11L);
        verify(purchaseDemandMapper).countBuyerDemands(5L, 0);
        verify(purchaseDemandMapper).selectBuyerDemands(5L, 0, 10L, 10);
    }

    @Test
    void buyerListReturnsEmptyPageWithoutSelectWhenTotalIsZero() {
        when(purchaseDemandMapper.countBuyerDemands(5L, null)).thenReturn(0L);

        DemandPageResponse<DemandResponse> empty = service.getBuyerDemands(5L, null, 1, 10);
        assertThat(empty.getTotal()).isEqualTo(0L);
        assertThat(empty.getTotalPages()).isEqualTo(0L);
        assertThat(empty.getRecords()).isEmpty();
        verify(purchaseDemandMapper, never())
                .selectBuyerDemands(anyLong(), any(), anyLong(), anyInt());
    }

    @Test
    void buyerListReturnsEmptyPageWithoutSelectWhenPageIsBeyondEnd() {
        when(purchaseDemandMapper.countBuyerDemands(5L, null)).thenReturn(5L);
        DemandPageResponse<DemandResponse> beyond = service.getBuyerDemands(5L, null, 2, 10);
        assertThat(beyond.getRecords()).isEmpty();
        assertThat(beyond.getTotal()).isEqualTo(5L);
        verify(purchaseDemandMapper, never())
                .selectBuyerDemands(anyLong(), any(), anyLong(), anyInt());
    }

    @Test
    void buyerListRejectsInvalidPaginationAndAuditFilter() {
        assertThrows(DemandBusinessException.class,
                () -> service.getBuyerDemands(5L, 0, 0, 10));
        assertThrows(DemandBusinessException.class,
                () -> service.getBuyerDemands(5L, 0, 1, 51));
        assertThrows(DemandBusinessException.class,
                () -> service.getBuyerDemands(5L, 3, 1, 10));
        assertThrows(DemandBusinessException.class,
                () -> service.getBuyerDemands(null, 0, 1, 10));
        verifyNoInteractions(purchaseDemandMapper);
    }

    @Test
    void buyerDetailUsesOwnershipScopeAndHidesMissingDemand() {
        when(purchaseDemandMapper.selectDemandByIdAndBuyerId(9L, 5L))
                .thenReturn(demand(9L, 5L, 0));

        DemandResponse result = service.getBuyerDemandDetail(5L, 9L);

        assertThat(result.getId()).isEqualTo(9L);
        assertThat(result.getBuyerId()).isEqualTo(5L);
        verify(purchaseDemandMapper).selectDemandByIdAndBuyerId(9L, 5L);

        DemandBusinessException ex = assertThrows(DemandBusinessException.class,
                () -> service.getBuyerDemandDetail(5L, 999L));
        assertThat(ex.getCode()).isEqualTo(DemandBusinessException.CODE_DEMAND_NOT_FOUND);
        assertThat(ex.getStatus().value()).isEqualTo(404);
    }

    @Test
    void updateDemandSendsOnlyEditableFieldsAndClearsAuditRemark() {
        PurchaseDemand existing = demand(9L, 5L, 0);
        existing.setAuditRemark("旧备注");
        PurchaseDemand saved = demand(9L, 5L, 0);
        saved.setTitle("更新后的需求");
        when(purchaseDemandMapper.selectDemandByIdAndBuyerId(9L, 5L))
                .thenReturn(existing, saved);
        when(productCategoryMapper.selectCategoryById(1L))
                .thenReturn(category(1L, 1));
        when(purchaseDemandMapper.updateDemand(any(PurchaseDemand.class))).thenReturn(1);
        DemandUpdateRequest request = new DemandUpdateRequest();
        request.setCategoryId(1L);
        request.setTitle("  更新后的需求  ");
        request.setQuantity(new BigDecimal("3.50"));

        DemandResponse result = service.updateDemand(5L, 9L, request);

        assertThat(result.getTitle()).isEqualTo("更新后的需求");
        ArgumentCaptor<PurchaseDemand> captor = ArgumentCaptor.forClass(PurchaseDemand.class);
        verify(purchaseDemandMapper).updateDemand(captor.capture());
        PurchaseDemand update = captor.getValue();
        assertThat(update.getId()).isEqualTo(9L);
        assertThat(update.getBuyerId()).isEqualTo(5L);
        assertThat(update.getTitle()).isEqualTo("更新后的需求");
        assertThat(update.getQuantity()).isEqualByComparingTo("3.50");
        assertThat(update.getAuditStatus()).isNull();
        assertThat(update.getAuditRemark()).isNull();
    }

    @Test
    void updateDemandRejectsMissingDemandAndNonPendingDemand() {
        when(purchaseDemandMapper.selectDemandByIdAndBuyerId(9L, 5L)).thenReturn(null);
        DemandUpdateRequest request = new DemandUpdateRequest();
        request.setCategoryId(1L);
        request.setTitle("需求");
        request.setQuantity(BigDecimal.ONE);
        DemandBusinessException missing = assertThrows(DemandBusinessException.class,
                () -> service.updateDemand(5L, 9L, request));
        assertThat(missing.getCode()).isEqualTo(DemandBusinessException.CODE_DEMAND_NOT_FOUND);

        when(purchaseDemandMapper.selectDemandByIdAndBuyerId(9L, 5L))
                .thenReturn(demand(9L, 5L, 1));
        DemandBusinessException notPending = assertThrows(DemandBusinessException.class,
                () -> service.updateDemand(5L, 9L, request));
        assertThat(notPending.getCode())
                .isEqualTo(DemandBusinessException.CODE_DEMAND_NOT_EDITABLE);
        verify(purchaseDemandMapper, never()).updateDemand(any(PurchaseDemand.class));
    }

    @Test
    void updateDemandRejectsCategoryThatIsNotEnabled() {
        when(purchaseDemandMapper.selectDemandByIdAndBuyerId(9L, 5L))
                .thenReturn(demand(9L, 5L, 0));
        when(productCategoryMapper.selectCategoryById(1L))
                .thenReturn(category(1L, 0));
        DemandUpdateRequest request = new DemandUpdateRequest();
        request.setCategoryId(1L);
        request.setTitle("新需求");
        request.setQuantity(BigDecimal.ONE);

        DemandBusinessException ex = assertThrows(DemandBusinessException.class,
                () -> service.updateDemand(5L, 9L, request));

        assertThat(ex.getCode()).isEqualTo(DemandBusinessException.CODE_INVALID_DEMAND_CATEGORY);
        verify(purchaseDemandMapper, never()).updateDemand(any(PurchaseDemand.class));
    }

    @Test
    void updateDemandConvertsConcurrentAuditToConflict() {
        PurchaseDemand pending = demand(9L, 5L, 0);
        PurchaseDemand approved = demand(9L, 5L, 1);
        when(purchaseDemandMapper.selectDemandByIdAndBuyerId(9L, 5L))
                .thenReturn(pending, approved);
        when(productCategoryMapper.selectCategoryById(1L))
                .thenReturn(category(1L, 1));
        when(purchaseDemandMapper.updateDemand(any(PurchaseDemand.class))).thenReturn(0);
        DemandUpdateRequest request = new DemandUpdateRequest();
        request.setCategoryId(1L);
        request.setTitle("新需求");
        request.setQuantity(BigDecimal.ONE);

        DemandBusinessException ex = assertThrows(DemandBusinessException.class,
                () -> service.updateDemand(5L, 9L, request));

        assertThat(ex.getCode()).isEqualTo(DemandBusinessException.CODE_DEMAND_NOT_EDITABLE);
        assertThat(ex.getStatus().value()).isEqualTo(409);
    }

    @Test
    void deleteDemandDeletesOwnedDemandRegardlessOfAuditStatus() {
        when(purchaseDemandMapper.deleteOwnedDemand(9L, 5L)).thenReturn(1);

        assertDoesNotThrow(() -> service.deleteDemand(5L, 9L));

        verify(purchaseDemandMapper).deleteOwnedDemand(9L, 5L);
        verify(purchaseDemandMapper, never()).selectDemandByIdAndBuyerId(9L, 5L);
    }

    @Test
    void deleteDemandReportsNotFoundWhenNoOwnedDemandWasDeleted() {
        when(purchaseDemandMapper.deleteOwnedDemand(9L, 5L)).thenReturn(0);
        DemandBusinessException missing = assertThrows(DemandBusinessException.class,
                () -> service.deleteDemand(5L, 9L));
        assertThat(missing.getCode()).isEqualTo(DemandBusinessException.CODE_DEMAND_NOT_FOUND);
        verify(purchaseDemandMapper, never()).selectDemandByIdAndBuyerId(anyLong(), anyLong());
    }

    @Test
    void adminListAppliesBothFiltersAndDoesNotRequireBuyerId() {
        when(purchaseDemandMapper.countAdminDemands(2, 3L)).thenReturn(3L);
        when(purchaseDemandMapper.selectAdminDemands(2, 3L, 0L, 10))
                .thenReturn(Collections.singletonList(demand(12L, 5L, 2)));

        DemandPageResponse<DemandResponse> result = service.getAdminDemands(2, 3L, 1, 10);

        assertThat(result.getTotal()).isEqualTo(3L);
        assertThat(result.getRecords()).extracting(DemandResponse::getBuyerId)
                .containsExactly(5L);
        verify(purchaseDemandMapper).countAdminDemands(2, 3L);
        verify(purchaseDemandMapper).selectAdminDemands(2, 3L, 0L, 10);
    }

    @Test
    void adminListRejectsInvalidFiltersAndPagination() {
        assertThrows(DemandBusinessException.class,
                () -> service.getAdminDemands(0, 0L, 1, 10));
        assertThrows(DemandBusinessException.class,
                () -> service.getAdminDemands(3, 1L, 1, 10));
        assertThrows(DemandBusinessException.class,
                () -> service.getAdminDemands(0, 1L, 0, 10));
        assertThrows(DemandBusinessException.class,
                () -> service.getAdminDemands(0, 1L, 1, 51));
        verifyNoInteractions(purchaseDemandMapper);
    }

    @Test
    void adminDetailIgnoresBuyerOwnershipFilter() {
        when(purchaseDemandMapper.selectDemandById(9L)).thenReturn(demand(9L, 5L, 1));

        DemandResponse result = service.getAdminDemandDetail(9L);

        assertThat(result.getBuyerId()).isEqualTo(5L);
        verify(purchaseDemandMapper).selectDemandById(9L);
    }

    @Test
    void auditDemandApprovesAndClearsRemark() {
        PurchaseDemand pending = demand(9L, 5L, 0);
        PurchaseDemand approved = demand(9L, 5L, 1);
        when(purchaseDemandMapper.selectDemandById(9L)).thenReturn(pending, approved);
        when(purchaseDemandMapper.auditDemand(9L, 1, null, 1)).thenReturn(1);

        DemandResponse result = service.auditDemand(9L,
                new DemandAuditRequest(1, "忽略我"));

        assertThat(result.getAuditStatus()).isEqualTo(1);
        assertThat(result.getAuditRemark()).isNull();
        verify(purchaseDemandMapper).auditDemand(9L, 1, null, 1);
    }

    @Test
    void auditDemandRejectStoresTrimmedRemark() {
        PurchaseDemand pending = demand(9L, 5L, 0);
        PurchaseDemand rejected = demand(9L, 5L, 2);
        rejected.setAuditRemark("信息不完整");
        when(purchaseDemandMapper.selectDemandById(9L)).thenReturn(pending, rejected);
        when(purchaseDemandMapper.auditDemand(9L, 2, "信息不完整", 0)).thenReturn(1);

        DemandResponse result = service.auditDemand(9L,
                new DemandAuditRequest(2, "  信息不完整  "));

        assertThat(result.getAuditStatus()).isEqualTo(2);
        assertThat(result.getAuditRemark()).isEqualTo("信息不完整");
        verify(purchaseDemandMapper).auditDemand(9L, 2, "信息不完整", 0);
    }

    @Test
    void auditDemandValidatesStatusAndRejectRemarkBeforeDatabase() {
        for (Integer status : new Integer[]{null, 0, 3}) {
            DemandBusinessException ex = assertThrows(DemandBusinessException.class,
                    () -> service.auditDemand(9L, new DemandAuditRequest(status, null)));
            assertThat(ex.getCode()).isEqualTo(DemandBusinessException.CODE_INVALID_REQUEST);
        }
        DemandBusinessException missingRemark = assertThrows(DemandBusinessException.class,
                () -> service.auditDemand(9L, new DemandAuditRequest(2, "   ")));
        assertThat(missingRemark.getCode())
                .isEqualTo(DemandBusinessException.CODE_DEMAND_AUDIT_REMARK_REQUIRED);
        DemandBusinessException longRemark = assertThrows(DemandBusinessException.class,
                () -> service.auditDemand(9L,
                        new DemandAuditRequest(2, repeat('备', 256))));
        assertThat(longRemark.getCode()).isEqualTo(DemandBusinessException.CODE_INVALID_REQUEST);
        DemandBusinessException nullRequest = assertThrows(DemandBusinessException.class,
                () -> service.auditDemand(9L, null));
        assertThat(nullRequest.getCode()).isEqualTo(DemandBusinessException.CODE_INVALID_REQUEST);
        verifyNoInteractions(purchaseDemandMapper);
    }

    @Test
    void auditDemandRejectsMissingAndAlreadyAuditedDemand() {
        when(purchaseDemandMapper.selectDemandById(9L)).thenReturn(null);
        DemandBusinessException missing = assertThrows(DemandBusinessException.class,
                () -> service.auditDemand(9L, new DemandAuditRequest(1, null)));
        assertThat(missing.getCode()).isEqualTo(DemandBusinessException.CODE_DEMAND_NOT_FOUND);

        when(purchaseDemandMapper.selectDemandById(9L)).thenReturn(demand(9L, 5L, 2));
        DemandBusinessException audited = assertThrows(DemandBusinessException.class,
                () -> service.auditDemand(9L, new DemandAuditRequest(1, null)));
        assertThat(audited.getCode())
                .isEqualTo(DemandBusinessException.CODE_DEMAND_ALREADY_AUDITED);
        assertThat(audited.getStatus().value()).isEqualTo(409);
        verify(purchaseDemandMapper, never()).auditDemand(anyLong(), any(), any(), any());
    }

    @Test
    void auditDemandConvertsConcurrentAuditToConflict() {
        when(purchaseDemandMapper.selectDemandById(9L))
                .thenReturn(demand(9L, 5L, 0), demand(9L, 5L, 1));
        when(purchaseDemandMapper.auditDemand(9L, 1, null, 1)).thenReturn(0);

        DemandBusinessException ex = assertThrows(DemandBusinessException.class,
                () -> service.auditDemand(9L, new DemandAuditRequest(1, null)));

        assertThat(ex.getCode())
                .isEqualTo(DemandBusinessException.CODE_DEMAND_ALREADY_AUDITED);
    }

    @Test
    void buyerApprovedUnreadCountAndReadMarkerUseLoginBuyer() {
        when(purchaseDemandMapper.countBuyerApprovedUnread(5L)).thenReturn(2L);

        assertThat(service.getBuyerApprovedUnreadCount(5L)).isEqualTo(2L);

        service.markBuyerApprovedUnreadAsRead(5L);

        verify(purchaseDemandMapper).countBuyerApprovedUnread(5L);
        verify(purchaseDemandMapper).markBuyerApprovedUnreadAsRead(5L);
    }

    @Test
    void mutatingMethodsAreTransactional() throws Exception {
        assertThat(PurchaseDemandServiceImpl.class
                .getMethod("createDemand", Long.class, DemandCreateRequest.class)
                .getAnnotation(Transactional.class)).isNotNull();
        assertThat(PurchaseDemandServiceImpl.class
                .getMethod("updateDemand", Long.class, Long.class, DemandUpdateRequest.class)
                .getAnnotation(Transactional.class)).isNotNull();
        assertThat(PurchaseDemandServiceImpl.class
                .getMethod("deleteDemand", Long.class, Long.class)
                .getAnnotation(Transactional.class)).isNotNull();
        assertThat(PurchaseDemandServiceImpl.class
                .getMethod("auditDemand", Long.class, DemandAuditRequest.class)
                .getAnnotation(Transactional.class)).isNotNull();
    }

    private ProductCategory category(Long id, int status) {
        ProductCategory category = new ProductCategory();
        category.setId(id);
        category.setCategoryName("水果");
        category.setStatus(status);
        return category;
    }

    private DemandCreateRequest createRequest() {
        return new DemandCreateRequest(1L, "采购水果", "采购说明",
                new BigDecimal("5.00"), new BigDecimal("2.80"),
                "广州市天河区", LocalDate.of(2027, 1, 10));
    }

    private PurchaseDemand demand(Long id, Long buyerId, int auditStatus) {
        PurchaseDemand demand = new PurchaseDemand();
        demand.setId(id);
        demand.setBuyerId(buyerId);
        demand.setCategoryId(1L);
        demand.setTitle("采购水果");
        demand.setDescription("采购说明");
        demand.setQuantity(new BigDecimal("5.00"));
        demand.setExpectedPrice(new BigDecimal("2.80"));
        demand.setDeliveryAddress("广州市天河区");
        demand.setDeadline(LocalDate.of(2027, 1, 10));
        demand.setAuditStatus(auditStatus);
        return demand;
    }

    private static String repeat(char value, int count) {
        StringBuilder builder = new StringBuilder(count);
        for (int i = 0; i < count; i++) {
            builder.append(value);
        }
        return builder.toString();
    }
}
