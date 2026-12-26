package com.yxnp.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

/**
 * 供应信息管理服务纯单元测试：Mockito 模拟 Mapper，不连接 MySQL。
 */
@ExtendWith(MockitoExtension.class)
class SupplyInfoServiceImplTest {

    @Mock
    private SupplyInfoMapper supplyInfoMapper;

    @Mock
    private SysUserMapper sysUserMapper;

    private SupplyInfoServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new SupplyInfoServiceImpl(supplyInfoMapper, sysUserMapper);
        lenient().when(sysUserMapper.selectCurrentUserById(2L))
                .thenReturn(user(2L, 1, 1));
        lenient().when(sysUserMapper.selectCurrentUserById(1L))
                .thenReturn(user(1L, 3, 1));
        lenient().when(sysUserMapper.selectCurrentUserById(4L))
                .thenReturn(user(4L, 2, 1));
        lenient().when(sysUserMapper.selectCurrentUserById(3L))
                .thenReturn(user(3L, 1, 0));
    }

    @Test
    void createSupplyStoresPendingOffShelfForSessionFarmerWithNormalizedFields() {
        SupplyInfoCreateRequest request = validCreateRequest();
        request.setProductName("  雷州青椒  ");
        request.setDescription("  新鲜青椒  ");
        request.setUnit("   ");
        request.setOrigin("  湛江  ");
        request.setImageUrl("   ");
        request.setStock(new BigDecimal("25"));
        when(supplyInfoMapper.countEnabledCategory(2L)).thenReturn(1);
        when(supplyInfoMapper.insertSupplyInfo(any(SupplyInfo.class))).thenAnswer(invocation -> {
            SupplyInfo supply = invocation.getArgument(0);
            supply.setId(100L);
            return 1;
        });
        SupplyInfoResponse expected = response(100L, 0, 0);
        when(supplyInfoMapper.selectResponseById(100L)).thenReturn(expected);

        SupplyInfoResponse actual = service.createSupply(2L, request);

        assertThat(actual).isSameAs(expected);
        ArgumentCaptor<SupplyInfo> captor = ArgumentCaptor.forClass(SupplyInfo.class);
        verify(supplyInfoMapper).insertSupplyInfo(captor.capture());
        SupplyInfo inserted = captor.getValue();
        assertThat(inserted.getFarmerId()).isEqualTo(2L);
        assertThat(inserted.getCategoryId()).isEqualTo(2L);
        assertThat(inserted.getProductName()).isEqualTo("雷州青椒");
        assertThat(inserted.getDescription()).isEqualTo("新鲜青椒");
        assertThat(inserted.getPrice()).isEqualByComparingTo("2.50");
        assertThat(inserted.getPrice().scale()).isEqualTo(2);
        assertThat(inserted.getUnit()).isEqualTo("斤");
        assertThat(inserted.getOrigin()).isEqualTo("湛江");
        assertThat(inserted.getImageUrl()).isNull();
        assertThat(inserted.getAuditStatus()).isEqualTo(0);
        assertThat(inserted.getAuditRemark()).isNull();
        assertThat(inserted.getShelfStatus()).isEqualTo(0);
        assertThat(inserted.getStock()).isEqualByComparingTo("25.00");
        assertThat(inserted.getStock().scale()).isEqualTo(2);
    }

    @Test
    void createSupplyAllowsZeroStock() {
        SupplyInfoCreateRequest request = validCreateRequest();
        request.setStock(new BigDecimal("0.000"));
        when(supplyInfoMapper.countEnabledCategory(2L)).thenReturn(1);
        when(supplyInfoMapper.insertSupplyInfo(any(SupplyInfo.class))).thenAnswer(invocation -> {
            SupplyInfo supply = invocation.getArgument(0);
            supply.setId(100L);
            return 1;
        });
        SupplyInfoResponse expected = response(100L, 0, 0);
        when(supplyInfoMapper.selectResponseById(100L)).thenReturn(expected);

        assertThat(service.createSupply(2L, request)).isSameAs(expected);

        ArgumentCaptor<SupplyInfo> captor = ArgumentCaptor.forClass(SupplyInfo.class);
        verify(supplyInfoMapper).insertSupplyInfo(captor.capture());
        assertThat(captor.getValue().getStock()).isEqualByComparingTo("0.00");
        assertThat(captor.getValue().getStock().scale()).isEqualTo(2);
    }

    @Test
    void createSupplyRejectsNullRequestForActiveFarmer() {
        SupplyInfoBusinessException ex = assertThrows(SupplyInfoBusinessException.class,
                () -> service.createSupply(2L, null));
        assertThat(ex.getCode()).isEqualTo(SupplyInfoBusinessException.CODE_INVALID_REQUEST);
        verify(supplyInfoMapper, never()).insertSupplyInfo(any(SupplyInfo.class));
    }

    @Test
    void createSupplyRequiresEnabledFarmerRole() {
        SupplyInfoCreateRequest request = validCreateRequest();
        assertThat(assertThrows(SupplyInfoBusinessException.class,
                () -> service.createSupply(4L, request)).getCode()).isEqualTo("FORBIDDEN_ROLE");
        assertThat(assertThrows(SupplyInfoBusinessException.class,
                () -> service.createSupply(3L, request)).getCode()).isEqualTo("ACCOUNT_DISABLED");
        assertThat(assertThrows(SupplyInfoBusinessException.class,
                () -> service.createSupply(null, request)).getCode()).isEqualTo("UNAUTHENTICATED");
        assertThat(assertThrows(SupplyInfoBusinessException.class,
                () -> service.createSupply(999L, request)).getCode()).isEqualTo("UNAUTHENTICATED");
        verify(supplyInfoMapper, never()).insertSupplyInfo(any(SupplyInfo.class));
    }

    @Test
    void createSupplyRejectsMissingOrDisabledCategory() {
        when(supplyInfoMapper.countEnabledCategory(2L)).thenReturn(0);
        SupplyInfoBusinessException ex = assertThrows(SupplyInfoBusinessException.class,
                () -> service.createSupply(2L, validCreateRequest()));
        assertThat(ex.getCode()).isEqualTo(SupplyInfoBusinessException.CODE_CATEGORY_NOT_AVAILABLE);
        verify(supplyInfoMapper, never()).insertSupplyInfo(any(SupplyInfo.class));
    }

    @Test
    void createSupplyValidatesRequiredFieldsPricePrecisionAndLengths() {
        SupplyInfoCreateRequest request = validCreateRequest();
        request.setCategoryId(null);
        assertInvalidCreate(request);
        request = validCreateRequest();
        request.setCategoryId(0L);
        assertInvalidCreate(request);
        request = validCreateRequest();
        request.setProductName("   ");
        assertInvalidCreate(request);
        request = validCreateRequest();
        request.setProductName(repeat('a', 101));
        assertInvalidCreate(request);
        request = validCreateRequest();
        request.setPrice(null);
        assertInvalidCreate(request);
        request = validCreateRequest();
        request.setPrice(BigDecimal.ZERO);
        assertInvalidCreate(request);
        request = validCreateRequest();
        request.setPrice(new BigDecimal("-0.01"));
        assertInvalidCreate(request);
        request = validCreateRequest();
        request.setPrice(new BigDecimal("1.234"));
        assertInvalidCreate(request);
        request = validCreateRequest();
        request.setPrice(new BigDecimal("100000000.00"));
        assertInvalidCreate(request);
        request = validCreateRequest();
        request.setStock(null);
        assertInvalidCreate(request);
        request = validCreateRequest();
        request.setStock(new BigDecimal("-0.01"));
        assertInvalidCreate(request);
        request = validCreateRequest();
        request.setStock(new BigDecimal("1.234"));
        assertInvalidCreate(request);
        request = validCreateRequest();
        request.setStock(new BigDecimal("10000000000.00"));
        assertInvalidCreate(request);
        request = validCreateRequest();
        request.setUnit(repeat('斤', 21));
        assertInvalidCreate(request);
        request = validCreateRequest();
        request.setDescription(repeat('描', 2001));
        assertInvalidCreate(request);
        request = validCreateRequest();
        request.setOrigin(repeat('地', 101));
        assertInvalidCreate(request);
        request = validCreateRequest();
        request.setImageUrl(repeat('a', 256));
        assertInvalidCreate(request);
        verify(supplyInfoMapper, never()).countEnabledCategory(anyLong());
        verify(supplyInfoMapper, never()).insertSupplyInfo(any(SupplyInfo.class));
    }

    @Test
    void farmerListUsesSessionFarmerFiltersAndPagination() {
        when(supplyInfoMapper.countFarmerSupplies(2L, 1, 0)).thenReturn(1L);
        SupplyInfoResponse row = response(7L, 1, 0);
        when(supplyInfoMapper.selectFarmerSupplies(2L, 1, 0, 0L, 10))
                .thenReturn(Collections.singletonList(row));

        SupplyInfoPageResponse actual = service.getFarmerSupplies(2L, 1, 0, 1, 10);

        assertThat(actual.getTotal()).isEqualTo(1L);
        assertThat(actual.getRecords()).containsExactly(row);
        verify(supplyInfoMapper).countFarmerSupplies(2L, 1, 0);
        verify(supplyInfoMapper).selectFarmerSupplies(2L, 1, 0, 0L, 10);
    }

    @Test
    void farmerListReturnsEmptyForPageBeyondTotalWithoutSelectingRows() {
        when(supplyInfoMapper.countFarmerSupplies(2L, null, null)).thenReturn(1L);
        SupplyInfoPageResponse actual = service.getFarmerSupplies(2L, null, null, 2, 10);
        assertThat(actual.getRecords()).isEmpty();
        assertThat(actual.getTotal()).isEqualTo(1L);
        assertThat(actual.getTotalPages()).isEqualTo(1L);
        verify(supplyInfoMapper, never()).selectFarmerSupplies(anyLong(), any(), any(), anyLong(), anyInt());
    }

    @Test
    void farmerListRejectsInvalidPageFilterAndPageSize() {
        assertInvalidFarmerList(null, null, 0, 10, "页码");
        assertInvalidFarmerList(null, null, 1, 0, "每页");
        assertInvalidFarmerList(null, null, 1, 51, "每页");
        assertInvalidFarmerList(3, null, 1, 10, "审核状态");
        assertInvalidFarmerList(-1, null, 1, 10, "审核状态");
        assertInvalidFarmerList(null, 2, 1, 10, "上下架状态");
        assertInvalidFarmerList(null, -1, 1, 10, "上下架状态");
        verify(supplyInfoMapper, never()).countFarmerSupplies(anyLong(), any(), any());
    }

    @Test
    void farmerListIsForbiddenForNonFarmer() {
        assertThat(assertThrows(SupplyInfoBusinessException.class,
                () -> service.getFarmerSupplies(4L, null, null, 1, 10)).getCode())
                .isEqualTo("FORBIDDEN_ROLE");
        verify(supplyInfoMapper, never()).countFarmerSupplies(anyLong(), any(), any());
    }

    @Test
    void farmerDetailReturnsOwnRecordAndRejectsOtherOwners() {
        SupplyInfoResponse expected = response(7L, 1);
        when(supplyInfoMapper.selectResponseForFarmer(7L, 2L)).thenReturn(expected);
        assertThat(service.getFarmerSupplyDetail(2L, 7L)).isSameAs(expected);

        when(supplyInfoMapper.selectResponseForFarmer(8L, 2L)).thenReturn(null);
        SupplyInfo other = entity(8L, 1L, 1, 1);
        when(supplyInfoMapper.selectById(8L)).thenReturn(other);
        assertThat(assertThrows(SupplyInfoBusinessException.class,
                () -> service.getFarmerSupplyDetail(2L, 8L)).getCode())
                .isEqualTo(SupplyInfoBusinessException.CODE_SUPPLY_ACCESS_DENIED);
    }

    @Test
    void farmerDetailRejectsMissingRecordAndInvalidId() {
        when(supplyInfoMapper.selectResponseForFarmer(9L, 2L)).thenReturn(null);
        when(supplyInfoMapper.selectById(9L)).thenReturn(null);
        assertThat(assertThrows(SupplyInfoBusinessException.class,
                () -> service.getFarmerSupplyDetail(2L, 9L)).getCode())
                .isEqualTo(SupplyInfoBusinessException.CODE_SUPPLY_NOT_FOUND);
        assertThat(assertThrows(SupplyInfoBusinessException.class,
                () -> service.getFarmerSupplyDetail(2L, 0L)).getCode())
                .isEqualTo("INVALID_REQUEST");
    }

    @Test
    void adminDetailUsesAdminRoleAndReturnsSupplyWithOwnerIdentity() {
        SupplyInfoResponse expected = response(7L, 1);
        when(supplyInfoMapper.selectResponseById(7L)).thenReturn(expected);

        assertThat(service.getAdminSupplyDetail(1L, 7L)).isSameAs(expected);
        verify(sysUserMapper).selectCurrentUserById(1L);
        verify(supplyInfoMapper).selectResponseById(7L);
    }

    @Test
    void adminDetailRejectsNonAdminBeforeQueryingSupply() {
        assertThat(assertThrows(SupplyInfoBusinessException.class,
                () -> service.getAdminSupplyDetail(4L, 7L)).getCode())
                .isEqualTo("FORBIDDEN_ROLE");
        assertThat(assertThrows(SupplyInfoBusinessException.class,
                () -> service.getAdminSupplyDetail(3L, 7L)).getCode())
                .isEqualTo("ACCOUNT_DISABLED");
        verify(supplyInfoMapper, never()).selectResponseById(anyLong());
    }

    @Test
    void adminDetailRejectsInvalidIdAndMissingSupply() {
        assertThat(assertThrows(SupplyInfoBusinessException.class,
                () -> service.getAdminSupplyDetail(1L, 0L)).getCode())
                .isEqualTo("INVALID_REQUEST");
        when(supplyInfoMapper.selectResponseById(99L)).thenReturn(null);
        assertThat(assertThrows(SupplyInfoBusinessException.class,
                () -> service.getAdminSupplyDetail(1L, 99L)).getCode())
                .isEqualTo(SupplyInfoBusinessException.CODE_SUPPLY_NOT_FOUND);
    }

    @Test
    void updateSupplyWritesWhitelistedContentAndReadsBack() {
        when(supplyInfoMapper.countEnabledCategory(2L)).thenReturn(1);
        SupplyInfo existing = entity(7L, 2L, 1, 1);
        when(supplyInfoMapper.selectByIdForUpdate(7L)).thenReturn(existing);
        when(supplyInfoMapper.updateSupplyInfo(any(SupplyInfo.class))).thenReturn(1);
        SupplyInfoResponse expected = response(7L, 0, 0);
        when(supplyInfoMapper.selectResponseForFarmer(7L, 2L)).thenReturn(expected);
        SupplyInfoUpdateRequest request = validUpdateRequest();

        SupplyInfoResponse actual = service.updateSupply(2L, 7L, request);

        assertThat(actual).isSameAs(expected);
        ArgumentCaptor<SupplyInfo> captor = ArgumentCaptor.forClass(SupplyInfo.class);
        verify(supplyInfoMapper).updateSupplyInfo(captor.capture());
        SupplyInfo saved = captor.getValue();
        assertThat(saved.getId()).isEqualTo(7L);
        assertThat(saved.getFarmerId()).isEqualTo(2L);
        assertThat(saved.getProductName()).isEqualTo("廉江红橙");
        assertThat(saved.getPrice()).isEqualByComparingTo("6.80");
        assertThat(saved.getAuditStatus()).isNull();
        assertThat(saved.getShelfStatus()).isEqualTo(0);
        assertThat(saved.getImageUrl()).isEqualTo("/images/orange.jpg");
    }

    @Test
    void updateSupplyRejectsOtherFarmerAndMissingRecord() {
        when(supplyInfoMapper.countEnabledCategory(2L)).thenReturn(1);
        when(supplyInfoMapper.selectByIdForUpdate(7L)).thenReturn(entity(7L, 1L, 1, 1));
        assertThat(assertThrows(SupplyInfoBusinessException.class,
                () -> service.updateSupply(2L, 7L, validUpdateRequest())).getCode())
                .isEqualTo(SupplyInfoBusinessException.CODE_SUPPLY_ACCESS_DENIED);
        verify(supplyInfoMapper, never()).updateSupplyInfo(any(SupplyInfo.class));

        when(supplyInfoMapper.selectByIdForUpdate(8L)).thenReturn(null);
        assertThat(assertThrows(SupplyInfoBusinessException.class,
                () -> service.updateSupply(2L, 8L, validUpdateRequest())).getCode())
                .isEqualTo(SupplyInfoBusinessException.CODE_SUPPLY_NOT_FOUND);
    }

    @Test
    void updateSupplyRejectsDisabledCategoryBeforeLockingSupply() {
        when(supplyInfoMapper.countEnabledCategory(2L)).thenReturn(0);
        assertThat(assertThrows(SupplyInfoBusinessException.class,
                () -> service.updateSupply(2L, 7L, validUpdateRequest())).getCode())
                .isEqualTo(SupplyInfoBusinessException.CODE_CATEGORY_NOT_AVAILABLE);
        verify(supplyInfoMapper, never()).selectByIdForUpdate(anyLong());
    }

    @Test
    void updateSupplyRejectsNullOrInvalidRequest() {
        assertThat(assertThrows(SupplyInfoBusinessException.class,
                () -> service.updateSupply(2L, 7L, null)).getCode()).isEqualTo("INVALID_REQUEST");
        SupplyInfoUpdateRequest request = validUpdateRequest();
        request.setProductName(" ");
        assertThat(assertThrows(SupplyInfoBusinessException.class,
                () -> service.updateSupply(2L, 7L, request)).getCode()).isEqualTo("INVALID_REQUEST");
        verify(supplyInfoMapper, never()).updateSupplyInfo(any(SupplyInfo.class));
    }

    @Test
    void deleteSupplyLocksChecksReferencesAndDeletesOffShelfOwnedRecord() {
        when(supplyInfoMapper.selectByIdForUpdate(7L)).thenReturn(entity(7L, 2L, 1, 0));
        when(supplyInfoMapper.deleteSupplyById(7L, 2L)).thenReturn(1);

        service.deleteSupply(2L, 7L);

        InOrder order = inOrder(supplyInfoMapper);
        order.verify(supplyInfoMapper).selectByIdForUpdate(7L);
        order.verify(supplyInfoMapper).countOrderItemsBySupplyId(7L);
        order.verify(supplyInfoMapper).countVirtualOrdersBySupplyId(7L);
        order.verify(supplyInfoMapper).countConsultMessagesBySupplyId(7L);
        order.verify(supplyInfoMapper).deleteSupplyById(7L, 2L);
    }

    @Test
    void deleteSupplyRejectsOnShelfRecordBeforeCheckingReferences() {
        when(supplyInfoMapper.selectByIdForUpdate(7L)).thenReturn(entity(7L, 2L, 1, 1));

        SupplyInfoBusinessException ex = assertThrows(SupplyInfoBusinessException.class,
                () -> service.deleteSupply(2L, 7L));

        assertThat(ex.getCode()).isEqualTo(SupplyInfoBusinessException.CODE_SUPPLY_ON_SHELF);
        assertThat(ex.getStatus().value()).isEqualTo(409);
        assertThat(ex.getMessage()).contains("先下架");
        verify(supplyInfoMapper, never()).deleteSupplyById(anyLong(), anyLong());
        verify(supplyInfoMapper, never()).countOrderItemsBySupplyId(7L);
        verify(supplyInfoMapper, never()).countVirtualOrdersBySupplyId(7L);
        verify(supplyInfoMapper, never()).countConsultMessagesBySupplyId(7L);
    }

    @Test
    void deleteSupplyAllowsOffShelfRecordWhoseOnlyReferenceIsChatProductCard() {
        when(supplyInfoMapper.selectByIdForUpdate(7L)).thenReturn(entity(7L, 2L, 1, 0));
        when(supplyInfoMapper.deleteSupplyById(7L, 2L)).thenReturn(1);

        service.deleteSupply(2L, 7L);

        verify(supplyInfoMapper).deleteSupplyById(7L, 2L);
    }

    @Test
    void deleteSupplyRejectsOrderReferenceAndLeavesRecord() {
        when(supplyInfoMapper.selectByIdForUpdate(7L)).thenReturn(entity(7L, 2L, 1, 0));
        when(supplyInfoMapper.countOrderItemsBySupplyId(7L)).thenReturn(2L);

        SupplyInfoBusinessException ex = assertThrows(SupplyInfoBusinessException.class,
                () -> service.deleteSupply(2L, 7L));

        assertThat(ex.getCode()).isEqualTo(SupplyInfoBusinessException.CODE_SUPPLY_IN_USE);
        verify(supplyInfoMapper, never()).deleteSupplyById(anyLong(), anyLong());
        verify(supplyInfoMapper, never()).countVirtualOrdersBySupplyId(7L);
        verify(supplyInfoMapper, never()).countConsultMessagesBySupplyId(7L);
    }

    @Test
    void deleteSupplyRejectsVirtualOrderReferenceAndLeavesRecord() {
        when(supplyInfoMapper.selectByIdForUpdate(7L)).thenReturn(entity(7L, 2L, 1, 0));
        when(supplyInfoMapper.countVirtualOrdersBySupplyId(7L)).thenReturn(1L);

        SupplyInfoBusinessException ex = assertThrows(SupplyInfoBusinessException.class,
                () -> service.deleteSupply(2L, 7L));

        assertThat(ex.getCode()).isEqualTo(SupplyInfoBusinessException.CODE_SUPPLY_IN_USE);
        verify(supplyInfoMapper, never()).deleteSupplyById(anyLong(), anyLong());
        verify(supplyInfoMapper, never()).countConsultMessagesBySupplyId(7L);
    }

    @Test
    void deleteSupplyRejectsLegacyConsultMessageReferenceAndLeavesRecord() {
        when(supplyInfoMapper.selectByIdForUpdate(7L)).thenReturn(entity(7L, 2L, 1, 0));
        when(supplyInfoMapper.countConsultMessagesBySupplyId(7L)).thenReturn(1L);

        SupplyInfoBusinessException ex = assertThrows(SupplyInfoBusinessException.class,
                () -> service.deleteSupply(2L, 7L));

        assertThat(ex.getCode()).isEqualTo(SupplyInfoBusinessException.CODE_SUPPLY_IN_USE);
        verify(supplyInfoMapper, never()).deleteSupplyById(anyLong(), anyLong());
    }

    @Test
    void deleteSupplyRejectsOtherOwnerBeforeCheckingReferences() {
        when(supplyInfoMapper.selectByIdForUpdate(7L)).thenReturn(entity(7L, 1L, 1, 1));

        SupplyInfoBusinessException ex = assertThrows(SupplyInfoBusinessException.class,
                () -> service.deleteSupply(2L, 7L));

        assertThat(ex.getCode()).isEqualTo(SupplyInfoBusinessException.CODE_SUPPLY_ACCESS_DENIED);
        verify(supplyInfoMapper, never()).countOrderItemsBySupplyId(anyLong());
        verify(supplyInfoMapper, never()).countVirtualOrdersBySupplyId(anyLong());
        verify(supplyInfoMapper, never()).countConsultMessagesBySupplyId(anyLong());
        verify(supplyInfoMapper, never()).deleteSupplyById(anyLong(), anyLong());
    }

    @Test
    void deleteSupplyRequiresValidOwnedExistingRecordAndActiveFarmer() {
        assertThat(assertThrows(SupplyInfoBusinessException.class,
                () -> service.deleteSupply(2L, 0L)).getCode()).isEqualTo("INVALID_REQUEST");
        when(supplyInfoMapper.selectByIdForUpdate(99L)).thenReturn(null);
        assertThat(assertThrows(SupplyInfoBusinessException.class,
                () -> service.deleteSupply(2L, 99L)).getCode())
                .isEqualTo(SupplyInfoBusinessException.CODE_SUPPLY_NOT_FOUND);
        assertThat(assertThrows(SupplyInfoBusinessException.class,
                () -> service.deleteSupply(4L, 7L)).getCode()).isEqualTo("FORBIDDEN_ROLE");
        assertThat(assertThrows(SupplyInfoBusinessException.class,
                () -> service.deleteSupply(3L, 7L)).getCode()).isEqualTo("ACCOUNT_DISABLED");
        verify(supplyInfoMapper, never()).deleteSupplyById(anyLong(), anyLong());
    }

    @Test
    void deleteSupplyMapsUnexpectedForeignKeyConflictToTheSameFriendlyError() {
        when(supplyInfoMapper.selectByIdForUpdate(7L)).thenReturn(entity(7L, 2L, 1, 0));
        when(supplyInfoMapper.deleteSupplyById(7L, 2L))
                .thenThrow(new DataIntegrityViolationException("foreign key"));

        SupplyInfoBusinessException ex = assertThrows(SupplyInfoBusinessException.class,
                () -> service.deleteSupply(2L, 7L));

        assertThat(ex.getCode()).isEqualTo(SupplyInfoBusinessException.CODE_SUPPLY_IN_USE);
    }

    @Test
    void approvedSupplyCanBeTakenOffShelfByItsOwner() {
        when(supplyInfoMapper.selectByIdForUpdate(7L)).thenReturn(entity(7L, 2L, 1, 1));
        when(supplyInfoMapper.updateShelfStatusForFarmer(7L, 2L, 0)).thenReturn(1);
        SupplyInfoResponse expected = response(7L, 1, 0);
        when(supplyInfoMapper.selectResponseForFarmer(7L, 2L)).thenReturn(expected);
        UpdateShelfStatusRequest request = new UpdateShelfStatusRequest();
        request.setShelfStatus(0);

        assertThat(service.updateShelfStatus(2L, 7L, request)).isSameAs(expected);
        verify(supplyInfoMapper).updateShelfStatusForFarmer(7L, 2L, 0);
    }

    @Test
    void pendingAndRejectedSupplyCannotChangeShelfStatus() {
        UpdateShelfStatusRequest request = new UpdateShelfStatusRequest();
        request.setShelfStatus(1);
        for (int auditStatus : new int[]{0, 2}) {
            when(supplyInfoMapper.selectByIdForUpdate(7L))
                    .thenReturn(entity(7L, 2L, auditStatus, 0));
            assertThat(assertThrows(SupplyInfoBusinessException.class,
                    () -> service.updateShelfStatus(2L, 7L, request)).getCode())
                    .isEqualTo(SupplyInfoBusinessException.CODE_SUPPLY_NOT_APPROVED);
        }
        verify(supplyInfoMapper, never()).updateShelfStatusForFarmer(anyLong(), anyLong(), anyInt());
    }

    @Test
    void shelfStatusRequiresValidValueOwnedExistingAndApprovedRecord() {
        UpdateShelfStatusRequest invalid = new UpdateShelfStatusRequest();
        invalid.setShelfStatus(2);
        assertThat(assertThrows(SupplyInfoBusinessException.class,
                () -> service.updateShelfStatus(2L, 7L, invalid)).getCode())
                .isEqualTo("INVALID_REQUEST");
        assertThat(assertThrows(SupplyInfoBusinessException.class,
                () -> service.updateShelfStatus(2L, 7L, null)).getCode())
                .isEqualTo("INVALID_REQUEST");

        when(supplyInfoMapper.selectByIdForUpdate(7L)).thenReturn(null);
        UpdateShelfStatusRequest valid = new UpdateShelfStatusRequest();
        valid.setShelfStatus(0);
        assertThat(assertThrows(SupplyInfoBusinessException.class,
                () -> service.updateShelfStatus(2L, 7L, valid)).getCode())
                .isEqualTo(SupplyInfoBusinessException.CODE_SUPPLY_NOT_FOUND);

        when(supplyInfoMapper.selectByIdForUpdate(7L)).thenReturn(entity(7L, 1L, 1, 1));
        assertThat(assertThrows(SupplyInfoBusinessException.class,
                () -> service.updateShelfStatus(2L, 7L, valid)).getCode())
                .isEqualTo(SupplyInfoBusinessException.CODE_SUPPLY_ACCESS_DENIED);
    }

    @Test
    void updateStockOnlyChangesStockForOwnSupplyEvenWhenPendingAndOffShelf() {
        when(supplyInfoMapper.selectByIdForUpdate(7L)).thenReturn(entity(7L, 2L, 0, 0));
        when(supplyInfoMapper.updateStockForFarmer(7L, 2L, new BigDecimal("0.00"))).thenReturn(1);
        SupplyInfoResponse expected = response(7L, 0, 0);
        expected.setStock(new BigDecimal("0.00"));
        when(supplyInfoMapper.selectResponseForFarmer(7L, 2L)).thenReturn(expected);
        UpdateStockRequest request = new UpdateStockRequest();
        request.setStock(new BigDecimal("0.000"));

        assertThat(service.updateStock(2L, 7L, request)).isSameAs(expected);

        verify(supplyInfoMapper).updateStockForFarmer(7L, 2L, new BigDecimal("0.00"));
        verify(supplyInfoMapper, never()).updateSupplyInfo(any(SupplyInfo.class));
        verify(supplyInfoMapper, never()).updateShelfStatusForFarmer(anyLong(), anyLong(), anyInt());
    }

    @Test
    void updateStockRejectsInvalidValuesBeforeLocking() {
        assertThat(assertThrows(SupplyInfoBusinessException.class,
                () -> service.updateStock(2L, 7L, null)).getCode()).isEqualTo("INVALID_REQUEST");
        UpdateStockRequest request = new UpdateStockRequest();
        assertInvalidStock(request);
        request.setStock(new BigDecimal("-0.01"));
        assertInvalidStock(request);
        request.setStock(new BigDecimal("1.234"));
        assertInvalidStock(request);
        request.setStock(new BigDecimal("10000000000.00"));
        assertInvalidStock(request);
        verify(supplyInfoMapper, never()).selectByIdForUpdate(anyLong());
        verify(supplyInfoMapper, never()).updateStockForFarmer(anyLong(), anyLong(), any());
    }

    @Test
    void updateStockRequiresActiveFarmerAndOwnedExistingSupply() {
        UpdateStockRequest request = new UpdateStockRequest();
        request.setStock(new BigDecimal("5"));
        assertThat(assertThrows(SupplyInfoBusinessException.class,
                () -> service.updateStock(4L, 7L, request)).getCode()).isEqualTo("FORBIDDEN_ROLE");
        assertThat(assertThrows(SupplyInfoBusinessException.class,
                () -> service.updateStock(3L, 7L, request)).getCode()).isEqualTo("ACCOUNT_DISABLED");
        assertThat(assertThrows(SupplyInfoBusinessException.class,
                () -> service.updateStock(null, 7L, request)).getCode()).isEqualTo("UNAUTHENTICATED");

        when(supplyInfoMapper.selectByIdForUpdate(8L)).thenReturn(null);
        assertThat(assertThrows(SupplyInfoBusinessException.class,
                () -> service.updateStock(2L, 8L, request)).getCode())
                .isEqualTo(SupplyInfoBusinessException.CODE_SUPPLY_NOT_FOUND);
        when(supplyInfoMapper.selectByIdForUpdate(7L)).thenReturn(entity(7L, 1L, 1, 1));
        assertThat(assertThrows(SupplyInfoBusinessException.class,
                () -> service.updateStock(2L, 7L, request)).getCode())
                .isEqualTo(SupplyInfoBusinessException.CODE_SUPPLY_ACCESS_DENIED);
        verify(supplyInfoMapper, never()).updateStockForFarmer(anyLong(), anyLong(), any());
    }

    @Test
    void adminCanListPendingSuppliesWithValidatedPaging() {
        when(supplyInfoMapper.countPendingSupplies()).thenReturn(20L);
        SupplyInfoResponse row = response(7L, 0);
        when(supplyInfoMapper.selectPendingSupplies(10L, 10))
                .thenReturn(Collections.singletonList(row));

        SupplyInfoPageResponse actual = service.getPendingSupplies(1L, 2, 10);

        assertThat(actual.getRecords()).containsExactly(row);
        assertThat(actual.getTotal()).isEqualTo(20L);
        assertThat(actual.getPage()).isEqualTo(2);
        assertThat(actual.getTotalPages()).isEqualTo(2L);
        verify(supplyInfoMapper).selectPendingSupplies(10L, 10);
    }

    @Test
    void adminPendingListRequiresAdminAndValidPage() {
        assertThat(assertThrows(SupplyInfoBusinessException.class,
                () -> service.getPendingSupplies(2L, 1, 10)).getCode()).isEqualTo("FORBIDDEN_ROLE");
        assertThat(assertThrows(SupplyInfoBusinessException.class,
                () -> service.getPendingSupplies(1L, 0, 10)).getCode()).isEqualTo("INVALID_REQUEST");
        assertThat(assertThrows(SupplyInfoBusinessException.class,
                () -> service.getPendingSupplies(1L, 1, 51)).getCode()).isEqualTo("INVALID_REQUEST");
        verify(supplyInfoMapper, never()).countPendingSupplies();
    }

    @Test
    void adminApprovalApprovesAndKeepsSupplyOffShelf() {
        when(supplyInfoMapper.selectByIdForUpdate(7L)).thenReturn(entity(7L, 2L, 0, 1));
        when(supplyInfoMapper.auditPendingSupply(7L, 1, null)).thenReturn(1);
        SupplyInfoResponse expected = response(7L, 1, 0);
        when(supplyInfoMapper.selectResponseById(7L)).thenReturn(expected);
        AuditSupplyRequest request = new AuditSupplyRequest();
        request.setAuditStatus(1);
        request.setAuditRemark("  以前填写的意见  ");

        assertThat(service.auditSupply(1L, 7L, request)).isSameAs(expected);
        verify(supplyInfoMapper).auditPendingSupply(7L, 1, null);
    }

    @Test
    void adminRejectionStoresTrimmedRemarkAndKeepsSupplyOffShelf() {
        when(supplyInfoMapper.selectByIdForUpdate(7L)).thenReturn(entity(7L, 2L, 0, 1));
        when(supplyInfoMapper.auditPendingSupply(7L, 2, "缺少产地")).thenReturn(1);
        SupplyInfoResponse expected = response(7L, 2, 0);
        when(supplyInfoMapper.selectResponseById(7L)).thenReturn(expected);
        AuditSupplyRequest request = new AuditSupplyRequest();
        request.setAuditStatus(2);
        request.setAuditRemark("  缺少产地  ");

        assertThat(service.auditSupply(1L, 7L, request)).isSameAs(expected);
        verify(supplyInfoMapper).auditPendingSupply(7L, 2, "缺少产地");
    }

    @Test
    void auditRejectsAlreadyAuditedMissingAndInvalidRequests() {
        AuditSupplyRequest request = new AuditSupplyRequest();
        request.setAuditStatus(1);

        when(supplyInfoMapper.selectByIdForUpdate(7L)).thenReturn(entity(7L, 2L, 1, 1));
        assertThat(assertThrows(SupplyInfoBusinessException.class,
                () -> service.auditSupply(1L, 7L, request)).getCode())
                .isEqualTo(SupplyInfoBusinessException.CODE_SUPPLY_ALREADY_AUDITED);

        when(supplyInfoMapper.selectByIdForUpdate(8L)).thenReturn(null);
        assertThat(assertThrows(SupplyInfoBusinessException.class,
                () -> service.auditSupply(1L, 8L, request)).getCode())
                .isEqualTo(SupplyInfoBusinessException.CODE_SUPPLY_NOT_FOUND);

        assertThat(assertThrows(SupplyInfoBusinessException.class,
                () -> service.auditSupply(1L, 7L, null)).getCode()).isEqualTo("INVALID_REQUEST");
        request.setAuditStatus(0);
        assertThat(assertThrows(SupplyInfoBusinessException.class,
                () -> service.auditSupply(1L, 7L, request)).getCode()).isEqualTo("INVALID_REQUEST");
        request.setAuditStatus(2);
        request.setAuditRemark(repeat('意', 256));
        assertThat(assertThrows(SupplyInfoBusinessException.class,
                () -> service.auditSupply(1L, 7L, request)).getCode()).isEqualTo("INVALID_REQUEST");
        verify(supplyInfoMapper, never()).auditPendingSupply(anyLong(), anyInt(), any());
    }

    @Test
    void auditRequiresActiveAdmin() {
        AuditSupplyRequest request = new AuditSupplyRequest();
        request.setAuditStatus(1);
        assertThat(assertThrows(SupplyInfoBusinessException.class,
                () -> service.auditSupply(2L, 7L, request)).getCode()).isEqualTo("FORBIDDEN_ROLE");
        assertThat(assertThrows(SupplyInfoBusinessException.class,
                () -> service.auditSupply(3L, 7L, request)).getCode()).isEqualTo("ACCOUNT_DISABLED");
        assertThat(assertThrows(SupplyInfoBusinessException.class,
                () -> service.auditSupply(null, 7L, request)).getCode()).isEqualTo("UNAUTHENTICATED");
        verify(supplyInfoMapper, never()).auditPendingSupply(anyLong(), anyInt(), any());
    }

    private void assertInvalidCreate(SupplyInfoCreateRequest request) {
        SupplyInfoBusinessException ex = assertThrows(SupplyInfoBusinessException.class,
                () -> service.createSupply(2L, request));
        assertThat(ex.getCode()).isEqualTo("INVALID_REQUEST");
    }

    private void assertInvalidStock(UpdateStockRequest request) {
        SupplyInfoBusinessException ex = assertThrows(SupplyInfoBusinessException.class,
                () -> service.updateStock(2L, 7L, request));
        assertThat(ex.getCode()).isEqualTo("INVALID_REQUEST");
    }

    private void assertInvalidFarmerList(Integer auditStatus, Integer shelfStatus,
                                         int page, int pageSize, String expectedMessagePart) {
        SupplyInfoBusinessException ex = assertThrows(SupplyInfoBusinessException.class,
                () -> service.getFarmerSupplies(2L, auditStatus, shelfStatus, page, pageSize));
        assertThat(ex.getCode()).isEqualTo("INVALID_REQUEST");
        assertThat(ex.getMessage()).contains(expectedMessagePart);
    }

    private SupplyInfoCreateRequest validCreateRequest() {
        SupplyInfoCreateRequest request = new SupplyInfoCreateRequest();
        request.setCategoryId(2L);
        request.setProductName("雷州青椒");
        request.setDescription("新鲜青椒");
        request.setPrice(new BigDecimal("2.5"));
        request.setUnit("斤");
        request.setOrigin("湛江");
        request.setImageUrl("/images/pepper.jpg");
        request.setStock(new BigDecimal("25"));
        return request;
    }

    private SupplyInfoUpdateRequest validUpdateRequest() {
        SupplyInfoUpdateRequest request = new SupplyInfoUpdateRequest();
        request.setCategoryId(2L);
        request.setProductName("  廉江红橙  ");
        request.setDescription("  皮薄多汁  ");
        request.setPrice(new BigDecimal("6.8"));
        request.setUnit(" 箱 ");
        request.setOrigin(" 湛江廉江 ");
        request.setImageUrl(" /images/orange.jpg ");
        return request;
    }

    private SupplyInfoResponse response(Long id, int auditStatus) {
        return response(id, auditStatus, 1);
    }

    private SupplyInfoResponse response(Long id, int auditStatus, int shelfStatus) {
        SupplyInfoResponse response = new SupplyInfoResponse();
        response.setId(id);
        response.setFarmerId(2L);
        response.setCategoryId(2L);
        response.setCategoryName("蔬菜");
        response.setProductName("雷州青椒");
        response.setPrice(new BigDecimal("2.50"));
        response.setUnit("斤");
        response.setAuditStatus(auditStatus);
        response.setShelfStatus(shelfStatus);
        response.setCreateTime(LocalDateTime.of(2026, 12, 23, 10, 0, 0));
        return response;
    }

    private SupplyInfo entity(Long id, Long farmerId, int auditStatus, int shelfStatus) {
        SupplyInfo supply = new SupplyInfo();
        supply.setId(id);
        supply.setFarmerId(farmerId);
        supply.setCategoryId(2L);
        supply.setProductName("雷州青椒");
        supply.setPrice(new BigDecimal("2.50"));
        supply.setUnit("斤");
        supply.setAuditStatus(auditStatus);
        supply.setShelfStatus(shelfStatus);
        return supply;
    }

    private SysUser user(Long id, int role, int status) {
        SysUser user = new SysUser();
        user.setId(id);
        user.setUsername("user" + id);
        user.setRole(role);
        user.setStatus(status);
        return user;
    }

    private String repeat(char c, int count) {
        StringBuilder builder = new StringBuilder(count);
        for (int i = 0; i < count; i++) {
            builder.append(c);
        }
        return builder.toString();
    }
}
