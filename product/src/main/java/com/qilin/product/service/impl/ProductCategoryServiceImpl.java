package com.qilin.product.service.impl;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.qilin.common.constants.BizCodeEnum;
import com.qilin.common.exception.BizException;
import com.qilin.product.dao.ProductCategoryDao;
import com.qilin.product.dao.ProductDao;
import com.qilin.product.dto.ProductCategoryDto;
import com.qilin.product.entity.Product;
import com.qilin.product.entity.ProductCategory;
import com.qilin.product.service.ProductCategoryService;
import com.qilin.product.vo.ProductCategoryVo;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * (ProductCategory)表服务实现类
 */
@Service("productCategoryService")
public class ProductCategoryServiceImpl extends ServiceImpl<ProductCategoryDao, ProductCategory>
        implements ProductCategoryService {

    private final ProductDao productDao;

    public ProductCategoryServiceImpl(ProductDao productDao) {
        this.productDao = productDao;
    }

    /**
     * 分类树：把平铺的分类按 parentId 组装成树
     */
    @Override
    public List<ProductCategoryVo> tree() {
        List<ProductCategory> all = list(new LambdaQueryWrapper<ProductCategory>()
                .orderByAsc(ProductCategory::getSort)
                .orderByAsc(ProductCategory::getId));
        return buildChildren(all, 0L);
    }

    private List<ProductCategoryVo> buildChildren(List<ProductCategory> all, Long parentId) {
        List<ProductCategoryVo> result = new ArrayList<>();
        for (ProductCategory category : all) {
            if (parentId.equals(category.getParentId())) {
                ProductCategoryVo vo = new ProductCategoryVo();
                BeanUtils.copyProperties(category, vo);
                vo.setChildren(buildChildren(all, category.getId()));
                result.add(vo);
            }
        }
        return result;
    }

    /**
     * 新增分类：parentId 为 0 是一级分类，否则是二级分类
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long saveCategory(ProductCategoryDto dto) {
        if (dto == null || StrUtil.isBlank(dto.getName())) {
            throw new BizException(BizCodeEnum.PRODUCT_PARAM_ERROR);
        }
        Long parentId = dto.getParentId() == null ? 0L : dto.getParentId();
        if (parentId != 0L) {
            ProductCategory parent = getById(parentId);
            if (parent == null || !Long.valueOf(0L).equals(parent.getParentId())) {
                throw new BizException(BizCodeEnum.PRODUCT_CATEGORY_NOT_EXIST);
            }
        }

        ProductCategory category = new ProductCategory();
        category.setParentId(parentId);
        category.setName(dto.getName());
        category.setLevel(parentId == 0L ? 1 : 2);
        category.setSort(dto.getSort() == null ? 0 : dto.getSort());
        category.setIcon(dto.getIcon());
        category.setStatus(dto.getStatus() == null ? 1 : dto.getStatus());
        category.setCreateTime(new Date());
        category.setUpdateTime(new Date());
        save(category);
        return category.getId();
    }

    /**
     * 修改分类
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean updateCategory(ProductCategoryDto dto) {
        if (dto == null || dto.getId() == null || getById(dto.getId()) == null) {
            throw new BizException(BizCodeEnum.PRODUCT_CATEGORY_NOT_EXIST);
        }
        if (StrUtil.isBlank(dto.getName())) {
            throw new BizException(BizCodeEnum.PRODUCT_PARAM_ERROR);
        }
        Long parentId = dto.getParentId() == null ? 0L : dto.getParentId();
        if (parentId.equals(dto.getId())) {
            throw new BizException(BizCodeEnum.PRODUCT_PARAM_ERROR);
        }
        if (parentId != 0L) {
            ProductCategory parent = getById(parentId);
            if (parent == null || !Long.valueOf(0L).equals(parent.getParentId())) {
                throw new BizException(BizCodeEnum.PRODUCT_CATEGORY_NOT_EXIST);
            }
            Long children = count(new LambdaQueryWrapper<ProductCategory>()
                    .eq(ProductCategory::getParentId, dto.getId()));
            if (children > 0) {
                throw new BizException(BizCodeEnum.PRODUCT_CATEGORY_HAS_CHILDREN);
            }
        }

        ProductCategory category = new ProductCategory();
        category.setId(dto.getId());
        category.setParentId(parentId);
        category.setName(dto.getName());
        category.setLevel(parentId == 0L ? 1 : 2);
        category.setSort(dto.getSort());
        category.setIcon(dto.getIcon());
        category.setStatus(dto.getStatus());
        category.setUpdateTime(new Date());
        updateById(category);
        return true;
    }

    /**
     * 删除分类：有子分类或已经被商品使用时不允许删
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean deleteCategory(Long id) {
        if (id == null || getById(id) == null) {
            throw new BizException(BizCodeEnum.PRODUCT_CATEGORY_NOT_EXIST);
        }
        Long children = count(new LambdaQueryWrapper<ProductCategory>().eq(ProductCategory::getParentId, id));
        if (children > 0) {
            throw new BizException(BizCodeEnum.PRODUCT_CATEGORY_HAS_CHILDREN);
        }
        Long products = productDao.selectCount(new LambdaQueryWrapper<Product>().eq(Product::getCategoryId, id));
        if (products > 0) {
            throw new BizException(BizCodeEnum.PRODUCT_CATEGORY_HAS_CHILDREN);
        }
        removeById(id);
        return true;
    }

}
