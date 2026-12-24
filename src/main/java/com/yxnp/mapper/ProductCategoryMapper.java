package com.yxnp.mapper;

import com.yxnp.entity.ProductCategory;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 农产品分类管理 Mapper。
 */
@Mapper
public interface ProductCategoryMapper {

    List<ProductCategory> selectAllCategories();

    List<ProductCategory> selectEnabledCategories();

    ProductCategory selectCategoryById(@Param("id") Long id);

    ProductCategory selectCategoryByName(@Param("categoryName") String categoryName);

    int insertCategory(ProductCategory category);

    int updateCategory(ProductCategory category);

    int updateCategoryStatus(@Param("id") Long id, @Param("status") Integer status);
}
