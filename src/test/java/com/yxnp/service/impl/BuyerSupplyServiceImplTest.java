package com.yxnp.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.yxnp.dto.SupplyInfoPageResponse;
import com.yxnp.dto.SupplyInfoResponse;
import com.yxnp.entity.SysUser;
import com.yxnp.exception.SupplyInfoBusinessException;
import com.yxnp.mapper.SupplyInfoMapper;
import com.yxnp.mapper.SysUserMapper;
import java.math.BigDecimal;
import java.util.Collections;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class BuyerSupplyServiceImplTest {

    private SupplyInfoMapper supplyInfoMapper;

    private SysUserMapper sysUserMapper;

    private BuyerSupplyServiceImpl service;

    @BeforeEach
    void setUp() {
        supplyInfoMapper = mock(SupplyInfoMapper.class);
        sysUserMapper = mock(SysUserMapper.class);
        service = new BuyerSupplyServiceImpl(supplyInfoMapper, sysUserMapper);
    }

    @Test
    void rejectsAnonymousMissingDisabledAndNonBuyerUsers() {
        SupplyInfoBusinessException anonymous = catchThrowableOfType(
                () -> service.getBuyerSupplies(null, null, null, null, 1, 10),
                SupplyInfoBusinessException.class);
        assertThat(anonymous.getCode()).isEqualTo("UNAUTHENTICATED");

        SupplyInfoBusinessException missing = catchThrowableOfType(
                () -> service.getBuyerSupplies(9L, null, null, null, 1, 10),
                SupplyInfoBusinessException.class);
        assertThat(missing.getCode()).isEqualTo("UNAUTHENTICATED");

        when(sysUserMapper.selectCurrentUserById(7L)).thenReturn(user(7L, 2, 0));
        SupplyInfoBusinessException disabled = catchThrowableOfType(
                () -> service.getBuyerSupplies(7L, null, null, null, 1, 10),
                SupplyInfoBusinessException.class);
        assertThat(disabled.getCode()).isEqualTo("ACCOUNT_DISABLED");

        when(sysUserMapper.selectCurrentUserById(8L)).thenReturn(user(8L, 1, 1));
        SupplyInfoBusinessException role = catchThrowableOfType(
                () -> service.getBuyerSupplies(8L, null, null, null, 1, 10),
                SupplyInfoBusinessException.class);
        assertThat(role.getCode()).isEqualTo("FORBIDDEN_ROLE");
        verify(supplyInfoMapper, never()).countBuyerSupplies(any(), any());
    }

    @Test
    void validatesPagingKeywordSortAndEnabledCategory() {
        when(sysUserMapper.selectCurrentUserById(10L)).thenReturn(user(10L, 2, 1));

        assertThat(catchThrowableOfType(
                () -> service.getBuyerSupplies(10L, null, null, null, 0, 10),
                SupplyInfoBusinessException.class).getCode()).isEqualTo("INVALID_REQUEST");
        assertThat(catchThrowableOfType(
                () -> service.getBuyerSupplies(10L, null, null, null, 1, 51),
                SupplyInfoBusinessException.class).getCode()).isEqualTo("INVALID_REQUEST");
        assertThat(catchThrowableOfType(
                () -> service.getBuyerSupplies(10L, null, null, "hottest", 1, 10),
                SupplyInfoBusinessException.class).getCode()).isEqualTo("INVALID_REQUEST");
        assertThat(catchThrowableOfType(
                () -> service.getBuyerSupplies(10L, repeat('a', 101), null, null, 1, 10),
                SupplyInfoBusinessException.class).getCode()).isEqualTo("INVALID_REQUEST");
        assertThat(catchThrowableOfType(
                () -> service.getBuyerSupplies(10L, null, 0L, null, 1, 10),
                SupplyInfoBusinessException.class).getCode()).isEqualTo("INVALID_REQUEST");

        when(supplyInfoMapper.countEnabledCategory(99L)).thenReturn(0);
        SupplyInfoBusinessException category = catchThrowableOfType(
                () -> service.getBuyerSupplies(10L, null, 99L, null, 1, 10),
                SupplyInfoBusinessException.class);
        assertThat(category.getCode()).isEqualTo("CATEGORY_NOT_AVAILABLE");
        verify(supplyInfoMapper, never()).countBuyerSupplies(any(), any());
    }

    @Test
    void normalizesFiltersAndUsesRequestedPriceSort() {
        when(sysUserMapper.selectCurrentUserById(10L)).thenReturn(user(10L, 2, 1));
        when(supplyInfoMapper.countEnabledCategory(3L)).thenReturn(1);
        when(supplyInfoMapper.countBuyerSupplies("菠萝", 3L)).thenReturn(12L);
        SupplyInfoResponse record = response(5L);
        when(supplyInfoMapper.selectBuyerSupplies("菠萝", 3L, "desc", 10L, 10))
                .thenReturn(Collections.singletonList(record));

        SupplyInfoPageResponse page = service.getBuyerSupplies(
                10L, "  菠萝  ", 3L, " DESC ", 2, 10);

        assertThat(page.getTotal()).isEqualTo(12L);
        assertThat(page.getTotalPages()).isEqualTo(2L);
        assertThat(page.getRecords()).containsExactly(record);
        assertThat(page.getRecords().get(0).getStock()).isEqualByComparingTo("25.00");
        verify(supplyInfoMapper).selectBuyerSupplies("菠萝", 3L, "desc", 10L, 10);
    }

    @Test
    void returnsEmptyPageWithoutListQueryWhenThereAreNoRowsOrOffsetIsBeyondTotal() {
        when(sysUserMapper.selectCurrentUserById(10L)).thenReturn(user(10L, 2, 1));
        when(supplyInfoMapper.countBuyerSupplies(null, null)).thenReturn(0L);
        SupplyInfoPageResponse empty = service.getBuyerSupplies(10L, null, null, null, 1, 10);
        assertThat(empty.getRecords()).isEmpty();
        assertThat(empty.getTotalPages()).isZero();

        when(supplyInfoMapper.countBuyerSupplies(null, null)).thenReturn(3L);
        SupplyInfoPageResponse beyond = service.getBuyerSupplies(10L, null, null, null, 3, 10);
        assertThat(beyond.getRecords()).isEmpty();
        assertThat(beyond.getTotal()).isEqualTo(3L);
        verify(supplyInfoMapper, never()).selectBuyerSupplies(any(), any(), any(), anyLong(), anyInt());
    }

    @Test
    void detailReturnsOnlyVisibleSupply() {
        when(sysUserMapper.selectCurrentUserById(10L)).thenReturn(user(10L, 2, 1));
        SupplyInfoResponse visible = response(5L);
        when(supplyInfoMapper.selectBuyerSupplyById(5L)).thenReturn(visible);
        assertThat(service.getBuyerSupplyDetail(10L, 5L)).isSameAs(visible);
    }

    @Test
    void detailUsesSameNotFoundErrorForHiddenOrMissingSupply() {
        when(sysUserMapper.selectCurrentUserById(10L)).thenReturn(user(10L, 2, 1));
        when(supplyInfoMapper.selectBuyerSupplyById(5L)).thenReturn(null);
        SupplyInfoBusinessException ex = catchThrowableOfType(
                () -> service.getBuyerSupplyDetail(10L, 5L),
                SupplyInfoBusinessException.class);
        assertThat(ex.getCode()).isEqualTo("SUPPLY_NOT_FOUND");
        assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(ex.getMessage()).doesNotContain("下架").doesNotContain("审核");
    }

    @Test
    void detailRejectsInvalidIdBeforeQuery() {
        when(sysUserMapper.selectCurrentUserById(10L)).thenReturn(user(10L, 2, 1));
        assertThat(catchThrowableOfType(
                () -> service.getBuyerSupplyDetail(10L, 0L),
                SupplyInfoBusinessException.class).getCode()).isEqualTo("INVALID_REQUEST");
        verify(supplyInfoMapper, never()).selectBuyerSupplyById(any());
    }

    private SysUser user(Long id, int role, int status) {
        SysUser user = new SysUser();
        user.setId(id);
        user.setRole(role);
        user.setStatus(status);
        return user;
    }

    private SupplyInfoResponse response(Long id) {
        SupplyInfoResponse response = new SupplyInfoResponse();
        response.setId(id);
        response.setProductName("徐闻菠萝");
        response.setPrice(new BigDecimal("3.80"));
        response.setStock(new BigDecimal("25.00"));
        return response;
    }

    private static String repeat(char c, int times) {
        StringBuilder builder = new StringBuilder(times);
        for (int i = 0; i < times; i++) {
            builder.append(c);
        }
        return builder.toString();
    }
}
