package com.qilin.product.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.qilin.product.dto.ProductCategoryDto;
import com.qilin.product.entity.ProductCategory;
import com.qilin.product.vo.ProductCategoryVo;

import java.util.List;

/**
 * (ProductCategory)表服务接口
 */
public interface ProductCategoryService extends IService<ProductCategory> {

    /**
     * 分类树
     */
    List<ProductCategoryVo> tree();

    /**
     * 新增分类
     */
    Long saveCategory(ProductCategoryDto dto);

    /**
     * 修改分类
     */
    boolean updateCategory(ProductCategoryDto dto);

    /**
     * 删除分类(有子分类或已被商品使用时不允许删除)
     */
    boolean deleteCategory(Long id);

}
