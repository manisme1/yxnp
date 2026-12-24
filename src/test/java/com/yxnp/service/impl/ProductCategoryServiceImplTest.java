package com.yxnp.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.yxnp.dto.CategoryCreateRequest;
import com.yxnp.dto.CategoryResponse;
import com.yxnp.dto.CategoryStatusRequest;
import com.yxnp.dto.CategoryUpdateRequest;
import com.yxnp.entity.ProductCategory;
import com.yxnp.exception.CategoryBusinessException;
import com.yxnp.mapper.ProductCategoryMapper;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

/**
 * 分类管理服务纯单元测试：Mockito 模拟 Mapper，不连接 MySQL。
 */
@ExtendWith(MockitoExtension.class)
class ProductCategoryServiceImplTest {

    @Mock
    private ProductCategoryMapper productCategoryMapper;

    private ProductCategoryServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ProductCategoryServiceImpl(productCategoryMapper);
    }

    @Test
    void getCategoriesMapsAllCategoriesIncludingDisabledOnes() {
        ProductCategory enabled = category(1L, "水果", 1, 1);
        ProductCategory disabled = category(2L, "粮油", 2, 0);
        when(productCategoryMapper.selectAllCategories())
                .thenReturn(Arrays.asList(enabled, disabled));

        List<CategoryResponse> result = service.getCategories();

        assertThat(result).extracting(CategoryResponse::getId).containsExactly(1L, 2L);
        assertThat(result).extracting(CategoryResponse::getCategoryName)
                .containsExactly("水果", "粮油");
        assertThat(result).extracting(CategoryResponse::getStatus).containsExactly(1, 0);
        verify(productCategoryMapper).selectAllCategories();
    }

    @Test
    void getEnabledCategoriesUsesEnabledQueryAndMapsResponses() {
        ProductCategory enabled = category(1L, "水果", 1, 1);
        when(productCategoryMapper.selectEnabledCategories())
                .thenReturn(Arrays.asList(enabled));

        List<CategoryResponse> result = service.getEnabledCategories();

        assertThat(result).extracting(CategoryResponse::getId).containsExactly(1L);
        assertThat(result).extracting(CategoryResponse::getCategoryName).containsExactly("水果");
        assertThat(result).extracting(CategoryResponse::getStatus).containsExactly(1);
        verify(productCategoryMapper).selectEnabledCategories();
        verify(productCategoryMapper, never()).selectAllCategories();
    }

    @Test
    void getEnabledCategoriesReturnsEmptyListWhenMapperReturnsNull() {
        when(productCategoryMapper.selectEnabledCategories()).thenReturn(null);

        assertThat(service.getEnabledCategories()).isEmpty();
    }

    @Test
    void createCategoryTrimsNameAppliesDefaultSortAndStoresEnabledStatus() {
        CategoryCreateRequest request = new CategoryCreateRequest("  特色农产品  ", "特色农产品分类", null);
        when(productCategoryMapper.selectCategoryByName("特色农产品")).thenReturn(null);
        when(productCategoryMapper.insertCategory(any(ProductCategory.class)))
                .thenAnswer(invocation -> {
                    ProductCategory inserted = invocation.getArgument(0);
                    inserted.setId(8L);
                    return 1;
                });
        ProductCategory saved = category(8L, "特色农产品", 0, 1);
        saved.setDescription("特色农产品分类");
        when(productCategoryMapper.selectCategoryById(8L)).thenReturn(saved);

        CategoryResponse result = service.createCategory(request);

        assertThat(result.getId()).isEqualTo(8L);
        assertThat(result.getCategoryName()).isEqualTo("特色农产品");
        assertThat(result.getSortOrder()).isEqualTo(0);
        assertThat(result.getStatus()).isEqualTo(1);

        ArgumentCaptor<ProductCategory> captor = ArgumentCaptor.forClass(ProductCategory.class);
        verify(productCategoryMapper).insertCategory(captor.capture());
        ProductCategory inserted = captor.getValue();
        assertThat(inserted.getCategoryName()).isEqualTo("特色农产品");
        assertThat(inserted.getDescription()).isEqualTo("特色农产品分类");
        assertThat(inserted.getSortOrder()).isEqualTo(0);
        assertThat(inserted.getStatus()).isEqualTo(1);
        assertThat(inserted.getCreateTime()).isNull();
        assertThat(inserted.getUpdateTime()).isNull();
    }

    @Test
    void createCategoryRejectsBlankName() {
        CategoryBusinessException ex = assertThrows(CategoryBusinessException.class,
                () -> service.createCategory(new CategoryCreateRequest("   ", null, 1)));

        assertThat(ex.getCode()).isEqualTo(CategoryBusinessException.CODE_INVALID_REQUEST);
        assertThat(ex.getMessage()).isEqualTo("分类名称不能为空");
        verifyNoInteractions(productCategoryMapper);
    }

    @Test
    void createCategoryRejectsNameLongerThanFiftyCharacters() {
        CategoryBusinessException ex = assertThrows(CategoryBusinessException.class,
                () -> service.createCategory(
                        new CategoryCreateRequest(repeat('名', 51), null, 1)));

        assertThat(ex.getCode()).isEqualTo(CategoryBusinessException.CODE_INVALID_REQUEST);
        assertThat(ex.getMessage()).isEqualTo("分类名称长度不能超过50");
        verifyNoInteractions(productCategoryMapper);
    }

    @Test
    void createCategoryRejectsDescriptionLongerThanTwoHundredFiftyFiveCharacters() {
        CategoryBusinessException ex = assertThrows(CategoryBusinessException.class,
                () -> service.createCategory(
                        new CategoryCreateRequest("特色农产品", repeat('说', 256), 1)));

        assertThat(ex.getCode()).isEqualTo(CategoryBusinessException.CODE_INVALID_REQUEST);
        assertThat(ex.getMessage()).isEqualTo("分类说明长度不能超过255");
        verifyNoInteractions(productCategoryMapper);
    }

    @Test
    void createCategoryRejectsDuplicateNameBeforeInsert() {
        when(productCategoryMapper.selectCategoryByName("水果"))
                .thenReturn(category(1L, "水果", 1, 1));

        CategoryBusinessException ex = assertThrows(CategoryBusinessException.class,
                () -> service.createCategory(new CategoryCreateRequest("水果", null, 2)));

        assertThat(ex.getCode())
                .isEqualTo(CategoryBusinessException.CODE_CATEGORY_NAME_ALREADY_EXISTS);
        assertThat(ex.getMessage()).isEqualTo("分类名称已存在");
        verify(productCategoryMapper, never()).insertCategory(any(ProductCategory.class));
    }

    @Test
    void createCategoryConvertsDatabaseUniqueConstraintRaceToBusinessError() {
        when(productCategoryMapper.selectCategoryByName("水果")).thenReturn(null);
        when(productCategoryMapper.insertCategory(any(ProductCategory.class)))
                .thenThrow(new DuplicateKeyException("duplicate category name"));

        CategoryBusinessException ex = assertThrows(CategoryBusinessException.class,
                () -> service.createCategory(new CategoryCreateRequest("水果", null, 2)));

        assertThat(ex.getCode())
                .isEqualTo(CategoryBusinessException.CODE_CATEGORY_NAME_ALREADY_EXISTS);
        assertThat(ex.getMessage()).isEqualTo("分类名称已存在");
        verify(productCategoryMapper, never()).selectCategoryById(any(Long.class));
    }

    @Test
    void updateCategoryUpdatesOnlyAllowedFieldsAndReturnsLatestDatabaseState() {
        ProductCategory existing = category(1L, "水果", 1, 1);
        ProductCategory updated = category(1L, "优质水果", 2, 1);
        updated.setDescription("优质水果及特色水果");
        when(productCategoryMapper.selectCategoryById(1L)).thenReturn(existing, updated);
        when(productCategoryMapper.selectCategoryByName("优质水果")).thenReturn(null);
        when(productCategoryMapper.updateCategory(any(ProductCategory.class))).thenReturn(1);

        CategoryResponse result = service.updateCategory(1L,
                new CategoryUpdateRequest("  优质水果  ", "优质水果及特色水果", 2));

        assertThat(result.getCategoryName()).isEqualTo("优质水果");
        assertThat(result.getSortOrder()).isEqualTo(2);
        assertThat(result.getStatus()).isEqualTo(1);

        ArgumentCaptor<ProductCategory> captor = ArgumentCaptor.forClass(ProductCategory.class);
        verify(productCategoryMapper).updateCategory(captor.capture());
        ProductCategory sent = captor.getValue();
        assertThat(sent.getId()).isEqualTo(1L);
        assertThat(sent.getCategoryName()).isEqualTo("优质水果");
        assertThat(sent.getDescription()).isEqualTo("优质水果及特色水果");
        assertThat(sent.getSortOrder()).isEqualTo(2);
        assertThat(sent.getStatus()).isNull();
    }

    @Test
    void updateCategoryAllowsKeepingOwnName() {
        ProductCategory existing = category(1L, "水果", 1, 1);
        when(productCategoryMapper.selectCategoryById(1L)).thenReturn(existing);
        when(productCategoryMapper.selectCategoryByName("水果")).thenReturn(existing);
        when(productCategoryMapper.updateCategory(any(ProductCategory.class))).thenReturn(1);

        CategoryResponse result = service.updateCategory(1L,
                new CategoryUpdateRequest("水果", "更新说明", 3));

        assertThat(result.getCategoryName()).isEqualTo("水果");
        verify(productCategoryMapper).updateCategory(any(ProductCategory.class));
    }

    @Test
    void updateCategoryRejectsMissingCategory() {
        when(productCategoryMapper.selectCategoryById(999L)).thenReturn(null);

        CategoryBusinessException ex = assertThrows(CategoryBusinessException.class,
                () -> service.updateCategory(999L,
                        new CategoryUpdateRequest("水果", null, 1)));

        assertThat(ex.getCode()).isEqualTo(CategoryBusinessException.CODE_CATEGORY_NOT_FOUND);
        verify(productCategoryMapper, never()).updateCategory(any(ProductCategory.class));
    }

    @Test
    void updateCategoryRejectsDuplicateNameOwnedByAnotherCategory() {
        when(productCategoryMapper.selectCategoryById(1L))
                .thenReturn(category(1L, "水果", 1, 1));
        when(productCategoryMapper.selectCategoryByName("粮油"))
                .thenReturn(category(2L, "粮油", 2, 1));

        CategoryBusinessException ex = assertThrows(CategoryBusinessException.class,
                () -> service.updateCategory(1L,
                        new CategoryUpdateRequest("粮油", null, 1)));

        assertThat(ex.getCode())
                .isEqualTo(CategoryBusinessException.CODE_CATEGORY_NAME_ALREADY_EXISTS);
        verify(productCategoryMapper, never()).updateCategory(any(ProductCategory.class));
    }

    @Test
    void updateCategoryConvertsDatabaseUniqueConstraintRaceToBusinessError() {
        when(productCategoryMapper.selectCategoryById(1L))
                .thenReturn(category(1L, "水果", 1, 1));
        when(productCategoryMapper.selectCategoryByName("粮油")).thenReturn(null);
        when(productCategoryMapper.updateCategory(any(ProductCategory.class)))
                .thenThrow(new DuplicateKeyException("duplicate category name"));

        CategoryBusinessException ex = assertThrows(CategoryBusinessException.class,
                () -> service.updateCategory(1L,
                        new CategoryUpdateRequest("粮油", null, 1)));

        assertThat(ex.getCode())
                .isEqualTo(CategoryBusinessException.CODE_CATEGORY_NAME_ALREADY_EXISTS);
        verify(productCategoryMapper).selectCategoryById(1L);
    }

    @Test
    void updateCategoryRejectsMissingSortOrder() {
        CategoryBusinessException ex = assertThrows(CategoryBusinessException.class,
                () -> service.updateCategory(1L,
                        new CategoryUpdateRequest("水果", null, null)));

        assertThat(ex.getCode()).isEqualTo(CategoryBusinessException.CODE_INVALID_REQUEST);
        assertThat(ex.getMessage()).isEqualTo("排序值必须是整数");
        verifyNoInteractions(productCategoryMapper);
    }

    @Test
    void updateCategoryStatusDisablesCategory() {
        when(productCategoryMapper.selectCategoryById(1L))
                .thenReturn(category(1L, "水果", 1, 1), category(1L, "水果", 1, 0));
        when(productCategoryMapper.updateCategoryStatus(1L, 0)).thenReturn(1);

        CategoryResponse result = service.updateCategoryStatus(
                1L, new CategoryStatusRequest(0));

        assertThat(result.getStatus()).isEqualTo(0);
        verify(productCategoryMapper).updateCategoryStatus(1L, 0);
    }

    @Test
    void updateCategoryStatusEnablesCategory() {
        when(productCategoryMapper.selectCategoryById(2L))
                .thenReturn(category(2L, "粮油", 2, 0), category(2L, "粮油", 2, 1));
        when(productCategoryMapper.updateCategoryStatus(2L, 1)).thenReturn(1);

        CategoryResponse result = service.updateCategoryStatus(
                2L, new CategoryStatusRequest(1));

        assertThat(result.getStatus()).isEqualTo(1);
        verify(productCategoryMapper).updateCategoryStatus(2L, 1);
    }

    @Test
    void updateCategoryStatusIsIdempotentForSameStatus() {
        ProductCategory existing = category(1L, "水果", 1, 0);
        when(productCategoryMapper.selectCategoryById(1L)).thenReturn(existing);

        CategoryResponse result = service.updateCategoryStatus(
                1L, new CategoryStatusRequest(0));

        assertThat(result.getStatus()).isEqualTo(0);
        verify(productCategoryMapper, never())
                .updateCategoryStatus(any(Long.class), any(Integer.class));
    }

    @Test
    void updateCategoryStatusRejectsInvalidStatus() {
        for (Integer invalidStatus : Arrays.asList(null, -1, 2, 3)) {
            CategoryBusinessException ex = assertThrows(CategoryBusinessException.class,
                    () -> service.updateCategoryStatus(
                            1L, new CategoryStatusRequest(invalidStatus)));

            assertThat(ex.getCode())
                    .isEqualTo(CategoryBusinessException.CODE_INVALID_REQUEST);
            assertThat(ex.getMessage()).isEqualTo("分类状态只能是0或1");
        }
        verifyNoInteractions(productCategoryMapper);
    }

    @Test
    void updateCategoryStatusRejectsMissingCategory() {
        when(productCategoryMapper.selectCategoryById(999L)).thenReturn(null);

        CategoryBusinessException ex = assertThrows(CategoryBusinessException.class,
                () -> service.updateCategoryStatus(999L, new CategoryStatusRequest(0)));

        assertThat(ex.getCode()).isEqualTo(CategoryBusinessException.CODE_CATEGORY_NOT_FOUND);
        verify(productCategoryMapper, never())
                .updateCategoryStatus(any(Long.class), any(Integer.class));
    }

    @Test
    void updateCategoryStatusRejectsInvalidIdBeforeQueryingMapper() {
        CategoryBusinessException ex = assertThrows(CategoryBusinessException.class,
                () -> service.updateCategoryStatus(0L, new CategoryStatusRequest(0)));

        assertThat(ex.getCode()).isEqualTo(CategoryBusinessException.CODE_INVALID_REQUEST);
        assertThat(ex.getMessage()).isEqualTo("分类ID必须大于0");
        verifyNoInteractions(productCategoryMapper);
    }

    private ProductCategory category(Long id, String name, int sortOrder, int status) {
        ProductCategory category = new ProductCategory();
        category.setId(id);
        category.setCategoryName(name);
        category.setDescription(name + "分类");
        category.setSortOrder(sortOrder);
        category.setStatus(status);
        category.setCreateTime(LocalDateTime.of(2026, 12, 23, 19, 0, 0));
        category.setUpdateTime(LocalDateTime.of(2026, 12, 23, 19, 0, 0));
        return category;
    }

    private static String repeat(char value, int count) {
        StringBuilder builder = new StringBuilder(count);
        for (int i = 0; i < count; i++) {
            builder.append(value);
        }
        return builder.toString();
    }
}
