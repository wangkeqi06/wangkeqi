package com.qilin.product.service.impl;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson2.JSON;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.qilin.common.constants.BizCodeEnum;
import com.qilin.common.constants.Constants;
import com.qilin.common.exception.BizException;
import com.qilin.product.dao.ProductCategoryDao;
import com.qilin.product.dao.ProductDao;
import com.qilin.product.dao.ProductSkuDao;
import com.qilin.product.dto.ProductDto;
import com.qilin.product.dto.ProductQuery;
import com.qilin.product.dto.ProductSkuDto;
import com.qilin.product.entity.Product;
import com.qilin.product.entity.ProductCategory;
import com.qilin.product.entity.ProductSku;
import com.qilin.product.service.ProductService;
import com.qilin.product.vo.ProductDetailVo;
import com.qilin.product.vo.ProductSkuVo;
import com.qilin.product.vo.ProductVo;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * (Product)表服务实现类
 */
@Service("productService")
public class ProductServiceImpl extends ServiceImpl<ProductDao, Product> implements ProductService {

    private static final int MAX_PAGE_SIZE = 100;

    @Autowired
    private ProductSkuDao productSkuDao;

    @Autowired
    private ProductCategoryDao productCategoryDao;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    /**
     * 前台商品列表：只查上架商品
     */
    @Override
    public IPage<ProductVo> pageList(ProductQuery query) {
        return pageByQuery(query, true);
    }

    /**
     * 后台商品列表：可以按状态过滤，不过滤就是全部
     */
    @Override
    public IPage<ProductVo> pageForAdmin(ProductQuery query) {
        return pageByQuery(query, false);
    }

    private IPage<ProductVo> pageByQuery(ProductQuery query, boolean onlyOnSale) {
        if (query == null) {
            query = new ProductQuery();
        }
        if (query.getPageNum() == null || query.getPageNum() < 1) {
            query.setPageNum(1);
        }
        if (query.getPageSize() == null || query.getPageSize() < 1) {
            query.setPageSize(10);
        } else if (query.getPageSize() > MAX_PAGE_SIZE) {
            query.setPageSize(MAX_PAGE_SIZE);
        }

        Page<Product> page = new Page<>(query.getPageNum(), query.getPageSize());
        LambdaQueryWrapper<Product> wrapper = new LambdaQueryWrapper<>();
        if (onlyOnSale) {
            //前台只看上架商品
            wrapper.eq(Product::getStatus, Constants.ProductStateEnum.ON_SALE.getIndex());
        } else if (query.getStatus() != null) {
            wrapper.eq(Product::getStatus, query.getStatus());
        }
        if (query.getCategoryId() != null) {
            // 点一级分类时，同时查询它下面所有二级分类的商品。
            List<ProductCategory> children = productCategoryDao.selectList(
                    new LambdaQueryWrapper<ProductCategory>()
                            .eq(ProductCategory::getParentId, query.getCategoryId())
                            .eq(ProductCategory::getStatus, 1));
            if (children.isEmpty()) {
                wrapper.eq(Product::getCategoryId, query.getCategoryId());
            } else {
                List<Long> categoryIds = new ArrayList<>();
                categoryIds.add(query.getCategoryId());
                children.forEach(category -> categoryIds.add(category.getId()));
                wrapper.in(Product::getCategoryId, categoryIds);
            }
        }
        wrapper.eq(query.getBrandId() != null, Product::getBrandId, query.getBrandId());
        wrapper.gt(Boolean.TRUE.equals(query.getInStock()), Product::getStock, 0);
        wrapper.like(StrUtil.isNotBlank(query.getKeyword()), Product::getName, query.getKeyword());
        wrapper.ge(query.getMinPrice() != null, Product::getPrice, query.getMinPrice());
        wrapper.le(query.getMaxPrice() != null, Product::getPrice, query.getMaxPrice());

        //排序：价格升/降、销量降，默认按创建时间倒序
        String sort = query.getSort();
        if ("price_asc".equals(sort)) {
            wrapper.orderByAsc(Product::getPrice);
        } else if ("price_desc".equals(sort)) {
            wrapper.orderByDesc(Product::getPrice);
        } else if ("sales_desc".equals(sort)) {
            wrapper.orderByDesc(Product::getSales);
        } else {
            wrapper.orderByDesc(Product::getCreateTime);
        }

        Page<Product> productPage = page(page, wrapper);
        return productPage.convert(this::toVo);
    }

    /**
     * 商品详情，带缓存：key 就是商品id
     */
    @Override
    @Cacheable(cacheNames = "product:detail", key = "#id")
    public ProductDetailVo detail(Long id) {
        return loadDetail(id, true);
    }

    @Override
    public ProductDetailVo adminDetail(Long id) {
        return loadDetail(id, false);
    }

    private ProductDetailVo loadDetail(Long id, boolean onlyOnSale) {
        Product product = getById(id);
        if (product == null) {
            throw new BizException(BizCodeEnum.PRODUCT_NOT_EXIST);
        }
        if (onlyOnSale && (product.getStatus() == null
                || product.getStatus() != Constants.ProductStateEnum.ON_SALE.getIndex())) {
            throw new BizException(BizCodeEnum.PRODUCT_OFF_SHELF);
        }
        ProductDetailVo vo = new ProductDetailVo();
        BeanUtils.copyProperties(product, vo);
        vo.setImages(parseImages(product.getImages()));

        ProductCategory category = productCategoryDao.selectById(product.getCategoryId());
        if (category != null) {
            vo.setCategoryName(category.getName());
        }

        List<ProductSku> skus = productSkuDao.selectList(new LambdaQueryWrapper<ProductSku>()
                .eq(ProductSku::getProductId, id)
                .orderByAsc(ProductSku::getId));
        vo.setSkus(skus.stream().map(this::toSkuVo).collect(Collectors.toList()));
        return vo;
    }

    /**
     * 新增商品 + SKU
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long saveProduct(ProductDto dto) {
        checkProduct(dto);

        Product product = new Product();
        BeanUtils.copyProperties(dto, product);
        product.setImages(JSON.toJSONString(dto.getImages() == null ? new ArrayList<>() : dto.getImages()));
        product.setStock(sumStock(dto.getSkus()));
        product.setSales(0);
        product.setStatus(dto.getStatus() == null
                ? Constants.ProductStateEnum.ON_SALE.getIndex() : dto.getStatus());
        product.setCreateTime(new Date());
        product.setUpdateTime(new Date());
        save(product);

        saveSkus(product.getId(), dto.getSkus(), Map.of());
        return product.getId();
    }

    /**
     * 修改商品 + SKU（SKU 整体覆盖）
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(cacheNames = "product:detail", key = "#dto.id")
    public boolean updateProduct(ProductDto dto) {
        if (dto == null || dto.getId() == null || getById(dto.getId()) == null) {
            throw new BizException(BizCodeEnum.PRODUCT_NOT_EXIST);
        }
        checkProduct(dto);

        Product product = new Product();
        BeanUtils.copyProperties(dto, product);
        product.setImages(JSON.toJSONString(dto.getImages() == null ? new ArrayList<>() : dto.getImages()));
        product.setStock(sumStock(dto.getSkus()));
        product.setUpdateTime(new Date());
        updateById(product);

        upsertSkus(dto.getId(), dto.getSkus());
        return true;
    }

    /**
     * 上下架
     */
    @Override
    @CacheEvict(cacheNames = "product:detail", key = "#id")
    public boolean changeStatus(Long id, Integer status) {
        if (status == null || (status != 0 && status != 1)) {
            throw new BizException(BizCodeEnum.PRODUCT_PARAM_ERROR);
        }
        Product product = getById(id);
        if (product == null) {
            throw new BizException(BizCodeEnum.PRODUCT_NOT_EXIST);
        }
        Product update = new Product();
        update.setId(id);
        update.setStatus(status);
        update.setUpdateTime(new Date());
        updateById(update);
        return true;
    }

    /**
     * 删除商品（同时删掉它的 SKU）
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(cacheNames = "product:detail", key = "#id")
    public boolean deleteProduct(Long id) {
        if (getById(id) == null) {
            throw new BizException(BizCodeEnum.PRODUCT_NOT_EXIST);
        }
        removeById(id);
        productSkuDao.delete(new LambdaQueryWrapper<ProductSku>().eq(ProductSku::getProductId, id));
        return true;
    }

    /**
     * 扣库存：先扣 SKU，再扣商品总库存，任意一步失败整单回滚
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(cacheNames = "product:detail", key = "#productId")
    public boolean reduceStock(Long productId, Long skuId, Integer num) {
        return reduceStock(productId, skuId, num, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(cacheNames = "product:detail", key = "#productId")
    public boolean reduceStock(Long productId, Long skuId, Integer num, String operationKey) {
        if (productId == null || skuId == null || num == null || num <= 0) {
            throw new BizException(BizCodeEnum.PRODUCT_PARAM_ERROR);
        }
        if (!claimOperation(operationKey, "REDUCE", productId, skuId, num)) {
            return true;
        }
        int skuRows = productSkuDao.reduceStock(productId, skuId, num);
        if (skuRows == 0) {
            throw new BizException(BizCodeEnum.PRODUCT_STOCK_NOT_ENOUGH);
        }
        int productRows = baseMapper.reduceStock(productId, num);
        if (productRows == 0) {
            throw new BizException(BizCodeEnum.PRODUCT_STOCK_NOT_ENOUGH);
        }
        return true;
    }

    /**
     * 回滚库存
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(cacheNames = "product:detail", key = "#productId")
    public boolean rollbackStock(Long productId, Long skuId, Integer num) {
        return rollbackStock(productId, skuId, num, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(cacheNames = "product:detail", key = "#productId")
    public boolean rollbackStock(Long productId, Long skuId, Integer num, String operationKey) {
        if (productId == null || skuId == null || num == null || num <= 0) {
            throw new BizException(BizCodeEnum.PRODUCT_PARAM_ERROR);
        }
        if (!claimOperation(operationKey, "ROLLBACK", productId, skuId, num)) {
            return true;
        }
        int skuRows = productSkuDao.rollbackStock(productId, skuId, num);
        if (skuRows == 0) {
            throw new BizException(BizCodeEnum.PRODUCT_SKU_EMPTY);
        }
        int productRows = baseMapper.rollbackStock(productId, num);
        if (productRows == 0) {
            throw new BizException(BizCodeEnum.PRODUCT_NOT_EXIST);
        }
        return true;
    }

    /**
     * The operation row and the stock mutation share one local transaction. A
     * retried request therefore cannot restore the same order line twice.
     */
    private boolean claimOperation(String operationKey, String type,
                                   Long productId, Long skuId, Integer num) {
        if (StrUtil.isBlank(operationKey)) {
            return true;
        }
        int inserted = jdbcTemplate.update("""
                INSERT IGNORE INTO stock_operation
                  (operation_key, operation_type, product_id, sku_id, quantity)
                VALUES (?, ?, ?, ?, ?)
                """, operationKey, type, productId, skuId, num);
        if (inserted == 1) {
            return true;
        }
        List<Map<String, Object>> existing = jdbcTemplate.queryForList("""
                SELECT operation_type, product_id, sku_id, quantity
                FROM stock_operation WHERE operation_key=?
                """, operationKey);
        if (existing.isEmpty()
                || !type.equals(String.valueOf(existing.get(0).get("operation_type")))
                || productId.longValue() != ((Number) existing.get(0).get("product_id")).longValue()
                || skuId.longValue() != ((Number) existing.get(0).get("sku_id")).longValue()
                || num.intValue() != ((Number) existing.get(0).get("quantity")).intValue()) {
            throw new BizException(409, "库存幂等键已被不同请求占用");
        }
        return false;
    }

    /**
     * 校验商品入参
     */
    private void checkProduct(ProductDto dto) {
        if (dto == null || StrUtil.isBlank(dto.getName()) || dto.getPrice() == null) {
            throw new BizException(BizCodeEnum.PRODUCT_PARAM_ERROR);
        }
        if (dto.getCategoryId() == null || productCategoryDao.selectById(dto.getCategoryId()) == null) {
            throw new BizException(BizCodeEnum.PRODUCT_CATEGORY_NOT_EXIST);
        }
        if (dto.getSkus() == null || dto.getSkus().isEmpty()) {
            throw new BizException(BizCodeEnum.PRODUCT_SKU_EMPTY);
        }
        for (ProductSkuDto sku : dto.getSkus()) {
            if (sku.getPrice() == null || sku.getStock() == null || sku.getStock() < 0) {
                throw new BizException(BizCodeEnum.PRODUCT_PARAM_ERROR);
            }
        }
    }

    /**
     * 批量保存SKU
     */
    private void saveSkus(Long productId, List<ProductSkuDto> skus,
                          Map<String, Integer> existingSales) {
        List<ProductSku> entities = skus.stream().map(skuDto -> {
            ProductSku sku = new ProductSku();
            sku.setProductId(productId);
            sku.setSkuCode(skuDto.getSkuCode());
            sku.setSpecs(skuDto.getSpecs() == null ? "{}" : JSON.toJSONString(skuDto.getSpecs()));
            sku.setPrice(skuDto.getPrice());
            sku.setStock(skuDto.getStock() == null ? 0 : skuDto.getStock());
            Integer providedSales = skuDto.getSales();
            if (providedSales == null) {
                providedSales = skuDto.getSkuCode() == null
                        ? 0 : existingSales.getOrDefault(skuDto.getSkuCode(), 0);
            }
            sku.setSales(Math.max(0, providedSales));
            sku.setImg(skuDto.getImg());
            sku.setCreateTime(new Date());
            sku.setUpdateTime(new Date());
            return sku;
        }).collect(Collectors.toList());
        productSkuDao.insertBatch(entities);
    }

    /**
     * 保留已有 SKU 主键，只把本次移除的 SKU 做逻辑删除。这样历史订单的
     * 延迟回库仍能命中原 SKU，而不会因为“先删后插”生成一批新 ID。
     */
    private void upsertSkus(Long productId, List<ProductSkuDto> skuDtos) {
        List<ProductSku> existing = productSkuDao.selectList(
                new LambdaQueryWrapper<ProductSku>().eq(ProductSku::getProductId, productId));
        Map<Long, ProductSku> byId = existing.stream()
                .collect(Collectors.toMap(ProductSku::getId, sku -> sku));
        Map<String, ProductSku> byCode = existing.stream()
                .filter(sku -> StrUtil.isNotBlank(sku.getSkuCode()))
                .collect(Collectors.toMap(ProductSku::getSkuCode, sku -> sku, (left, right) -> left));
        Set<String> seenCodes = new HashSet<>();
        Set<Long> retainedIds = new HashSet<>();

        for (ProductSkuDto dto : skuDtos) {
            ProductSku target = null;
            if (dto.getId() != null) {
                target = byId.get(dto.getId());
                if (target == null) {
                    throw new BizException(BizCodeEnum.PRODUCT_PARAM_ERROR);
                }
            } else if (StrUtil.isNotBlank(dto.getSkuCode())) {
                target = byCode.get(dto.getSkuCode());
            }

            if (StrUtil.isNotBlank(dto.getSkuCode()) && !seenCodes.add(dto.getSkuCode())) {
                throw new BizException(BizCodeEnum.PRODUCT_PARAM_ERROR);
            }

            if (target == null) {
                ProductSku created = toSkuEntity(productId, dto);
                created.setCreateTime(new Date());
                created.setUpdateTime(new Date());
                created.setDeleted(0);
                productSkuDao.insertBatch(List.of(created));
                if (created.getId() != null) {
                    retainedIds.add(created.getId());
                    byId.put(created.getId(), created);
                }
                if (StrUtil.isNotBlank(created.getSkuCode())) {
                    byCode.put(created.getSkuCode(), created);
                }
                continue;
            }

            target.setSkuCode(dto.getSkuCode());
            target.setSpecs(dto.getSpecs() == null ? "{}" : JSON.toJSONString(dto.getSpecs()));
            target.setPrice(dto.getPrice());
            target.setStock(dto.getStock());
            if (dto.getSales() != null) {
                target.setSales(Math.max(0, dto.getSales()));
            }
            target.setImg(dto.getImg());
            target.setDeleted(0);
            target.setUpdateTime(new Date());
            productSkuDao.updateById(target);
            retainedIds.add(target.getId());
        }

        for (ProductSku old : existing) {
            if (!retainedIds.contains(old.getId())) {
                productSkuDao.deleteById(old.getId());
            }
        }
    }

    private ProductSku toSkuEntity(Long productId, ProductSkuDto skuDto) {
        ProductSku sku = new ProductSku();
        sku.setProductId(productId);
        sku.setSkuCode(skuDto.getSkuCode());
        sku.setSpecs(skuDto.getSpecs() == null ? "{}" : JSON.toJSONString(skuDto.getSpecs()));
        sku.setPrice(skuDto.getPrice());
        sku.setStock(skuDto.getStock() == null ? 0 : skuDto.getStock());
        sku.setSales(skuDto.getSales() == null ? 0 : Math.max(0, skuDto.getSales()));
        sku.setImg(skuDto.getImg());
        return sku;
    }

    /**
     * 商品总库存 = 各SKU库存之和
     */
    private int sumStock(List<ProductSkuDto> skus) {
        return skus.stream().mapToInt(sku -> sku.getStock() == null ? 0 : sku.getStock()).sum();
    }

    private ProductVo toVo(Product product) {
        ProductVo vo = new ProductVo();
        BeanUtils.copyProperties(product, vo);
        vo.setImages(parseImages(product.getImages()));
        return vo;
    }

    private ProductSkuVo toSkuVo(ProductSku sku) {
        ProductSkuVo vo = new ProductSkuVo();
        BeanUtils.copyProperties(sku, vo);
        vo.setSpecs(parseSpecs(sku.getSpecs()));
        return vo;
    }

    /**
     * 数据库里存的是 JSON 数组字符串，返回给前端时还原成 List
     */
    private List<String> parseImages(String json) {
        if (StrUtil.isBlank(json)) {
            return new ArrayList<>();
        }
        try {
            return JSON.parseArray(json, String.class);
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    /**
     * 数据库里存的是 JSON 对象字符串，返回给前端时还原成 Map
     */
    private Map<String, String> parseSpecs(String json) {
        if (StrUtil.isBlank(json)) {
            return new LinkedHashMap<>();
        }
        try {
            Map<String, Object> map = JSON.parseObject(json);
            Map<String, String> result = new LinkedHashMap<>();
            if (map != null) {
                map.forEach((key, value) -> result.put(key, value == null ? null : String.valueOf(value)));
            }
            return result;
        } catch (Exception e) {
            return new LinkedHashMap<>();
        }
    }

}
