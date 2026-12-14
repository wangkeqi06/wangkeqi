package com.qilin.product.service.impl;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson2.JSON;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.qilin.common.constants.BizCodeEnum;
import com.qilin.common.constants.Constants;
import com.qilin.common.constants.Constants.ProductStateEnum;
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
import com.qilin.product.es.ProductEsService;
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
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * (Product)表服务实现类
 */
@Service("productService")
public class ProductServiceImpl extends ServiceImpl<ProductDao, Product> implements ProductService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final String EMPTY_SPECS = "{}";

    @Autowired
    private ProductSkuDao productSkuDao;

    @Autowired
    private ProductCategoryDao productCategoryDao;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    /** ES 未启用时容器中没有该 Bean，required=false 保证默认行为与原来一致。 */
    @Autowired(required = false)
    private ProductEsService productEsService;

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
        normalizePage(query);

        // 一级分类展开为“父分类 + 其下启用的二级分类”，ES 与 MySQL 共用同一套口径。
        List<Long> categoryIds = resolveCategoryIds(query);

        // 有关键词时优先走 ES+IK 分词检索；ES 未启用、不可用或查询异常时自动回退 MySQL。
        if (StrUtil.isNotBlank(query.getKeyword()) && productEsService != null) {
            IPage<ProductVo> esPage = productEsService.search(query, onlyOnSale, categoryIds);
            if (esPage != null) {
                return esPage;
            }
        }
        return mysqlPage(query, onlyOnSale, categoryIds);
    }

    private void normalizePage(ProductQuery query) {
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
    }

    /**
     * 点一级分类时，同时查询它下面所有二级分类的商品；无分类条件时返回 null。
     */
    private List<Long> resolveCategoryIds(ProductQuery query) {
        if (query.getCategoryId() == null) {
            return null;
        }
        List<ProductCategory> children = productCategoryDao.selectList(
                new LambdaQueryWrapper<ProductCategory>()
                        .eq(ProductCategory::getParentId, query.getCategoryId())
                        .eq(ProductCategory::getStatus, 1));
        return Stream.concat(Stream.of(query.getCategoryId()),
                        children.stream().map(ProductCategory::getId))
                .toList();
    }

    private IPage<ProductVo> mysqlPage(ProductQuery query, boolean onlyOnSale, List<Long> categoryIds) {
        LambdaQueryWrapper<Product> wrapper = new LambdaQueryWrapper<>();
        if (onlyOnSale) {
            // 前台只看上架商品
            wrapper.eq(Product::getStatus, ProductStateEnum.ON_SALE.getIndex());
        } else if (query.getStatus() != null) {
            wrapper.eq(Product::getStatus, query.getStatus());
        }
        wrapper.in(categoryIds != null, Product::getCategoryId, categoryIds);
        wrapper.eq(query.getBrandId() != null, Product::getBrandId, query.getBrandId());
        wrapper.gt(Boolean.TRUE.equals(query.getInStock()), Product::getStock, 0);
        wrapper.like(StrUtil.isNotBlank(query.getKeyword()), Product::getName, query.getKeyword());
        wrapper.ge(query.getMinPrice() != null, Product::getPrice, query.getMinPrice());
        wrapper.le(query.getMaxPrice() != null, Product::getPrice, query.getMaxPrice());

        // 排序：价格升/降、销量降，默认按创建时间倒序
        switch (StrUtil.blankToDefault(query.getSort(), "")) {
            case "price_asc" -> wrapper.orderByAsc(Product::getPrice);
            case "price_desc" -> wrapper.orderByDesc(Product::getPrice);
            case "sales_desc" -> wrapper.orderByDesc(Product::getSales);
            default -> wrapper.orderByDesc(Product::getCreateTime);
        }

        Page<Product> productPage = page(new Page<>(query.getPageNum(), query.getPageSize()), wrapper);
        return productPage.convert(this::toVo);
    }

    /**
     * 本地事务提交后再同步 ES，避免数据库回滚后索引残留脏文档；
     * 无事务上下文（如单元测试直接调用）时立即执行。ES 内部已吞掉异常，不影响主流程。
     */
    private void runAfterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
            return;
        }
        action.run();
    }

    private void syncEsAfterCommit(Long productId) {
        if (productEsService != null && productId != null) {
            runAfterCommit(() -> productEsService.syncById(productId));
        }
    }

    private void deleteEsAfterCommit(Long productId) {
        if (productEsService != null && productId != null) {
            runAfterCommit(() -> productEsService.deleteById(productId));
        }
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
                || product.getStatus() != ProductStateEnum.ON_SALE.getIndex())) {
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

        Product product = buildProductEntity(dto);
        product.setSales(0);
        product.setStatus(dto.getStatus() == null ? ProductStateEnum.ON_SALE.getIndex() : dto.getStatus());
        product.setCreateTime(new Date());
        product.setUpdateTime(new Date());
        save(product);

        saveSkus(product.getId(), dto.getSkus());
        syncEsAfterCommit(product.getId());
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

        Product product = buildProductEntity(dto);
        product.setId(dto.getId());
        product.setUpdateTime(new Date());
        updateById(product);

        upsertSkus(dto.getId(), dto.getSkus());
        syncEsAfterCommit(dto.getId());
        return true;
    }

    /** 商品主表字段（不含主键、销量、状态与时间戳），新增与修改共用。 */
    private Product buildProductEntity(ProductDto dto) {
        Product product = new Product();
        BeanUtils.copyProperties(dto, product);
        product.setImages(JSON.toJSONString(dto.getImages() == null ? new ArrayList<>() : dto.getImages()));
        product.setStock(sumStock(dto.getSkus()));
        return product;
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
        if (getById(id) == null) {
            throw new BizException(BizCodeEnum.PRODUCT_NOT_EXIST);
        }
        Product update = new Product();
        update.setId(id);
        update.setStatus(status);
        update.setUpdateTime(new Date());
        updateById(update);
        syncEsAfterCommit(id);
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
        deleteEsAfterCommit(id);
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
        checkStockArgs(productId, skuId, num);
        if (!claimOperation(operationKey, "REDUCE", productId, skuId, num)) {
            return true;
        }
        if (productSkuDao.reduceStock(productId, skuId, num) == 0) {
            throw new BizException(BizCodeEnum.PRODUCT_STOCK_NOT_ENOUGH);
        }
        if (baseMapper.reduceStock(productId, num) == 0) {
            throw new BizException(BizCodeEnum.PRODUCT_STOCK_NOT_ENOUGH);
        }
        syncEsAfterCommit(productId);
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
        checkStockArgs(productId, skuId, num);
        if (!claimOperation(operationKey, "ROLLBACK", productId, skuId, num)) {
            return true;
        }
        if (productSkuDao.rollbackStock(productId, skuId, num) == 0) {
            throw new BizException(BizCodeEnum.PRODUCT_SKU_EMPTY);
        }
        if (baseMapper.rollbackStock(productId, num) == 0) {
            throw new BizException(BizCodeEnum.PRODUCT_NOT_EXIST);
        }
        syncEsAfterCommit(productId);
        return true;
    }

    private void checkStockArgs(Long productId, Long skuId, Integer num) {
        if (productId == null || skuId == null || num == null || num <= 0) {
            throw new BizException(BizCodeEnum.PRODUCT_PARAM_ERROR);
        }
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
        Map<String, Object> row = existing.isEmpty() ? null : existing.get(0);
        if (row == null
                || !type.equals(String.valueOf(row.get("operation_type")))
                || productId.longValue() != ((Number) row.get("product_id")).longValue()
                || skuId.longValue() != ((Number) row.get("sku_id")).longValue()
                || num.intValue() != ((Number) row.get("quantity")).intValue()) {
            throw new BizException(409, "该请求已处理，请勿重复提交");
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
     * 批量保存SKU（新增商品时使用，销量缺省为 0）
     */
    private void saveSkus(Long productId, List<ProductSkuDto> skus) {
        List<ProductSku> entities = skus.stream().map(skuDto -> {
            ProductSku sku = toSkuEntity(productId, skuDto, 0);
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
            ProductSku target = findExistingSku(dto, byId, byCode);
            if (StrUtil.isNotBlank(dto.getSkuCode()) && !seenCodes.add(dto.getSkuCode())) {
                throw new BizException(BizCodeEnum.PRODUCT_PARAM_ERROR);
            }
            if (target == null) {
                retainedIds.add(createSku(productId, dto, byId, byCode));
                continue;
            }
            updateSku(target, dto);
            retainedIds.add(target.getId());
        }

        for (ProductSku old : existing) {
            if (!retainedIds.contains(old.getId())) {
                productSkuDao.deleteById(old.getId());
            }
        }
    }

    /** 优先按主键匹配，其次按 skuCode 匹配；都匹配不到返回 null（视为新增）。 */
    private ProductSku findExistingSku(ProductSkuDto dto, Map<Long, ProductSku> byId,
                                       Map<String, ProductSku> byCode) {
        if (dto.getId() != null) {
            ProductSku target = byId.get(dto.getId());
            if (target == null) {
                throw new BizException(BizCodeEnum.PRODUCT_PARAM_ERROR);
            }
            return target;
        }
        return StrUtil.isNotBlank(dto.getSkuCode()) ? byCode.get(dto.getSkuCode()) : null;
    }

    private Long createSku(Long productId, ProductSkuDto dto,
                           Map<Long, ProductSku> byId, Map<String, ProductSku> byCode) {
        ProductSku created = toSkuEntity(productId, dto, 0);
        created.setCreateTime(new Date());
        created.setUpdateTime(new Date());
        created.setDeleted(0);
        productSkuDao.insertBatch(List.of(created));
        if (created.getId() != null) {
            byId.put(created.getId(), created);
        }
        if (StrUtil.isNotBlank(created.getSkuCode())) {
            byCode.put(created.getSkuCode(), created);
        }
        return created.getId();
    }

    private void updateSku(ProductSku target, ProductSkuDto dto) {
        target.setSkuCode(dto.getSkuCode());
        target.setSpecs(dto.getSpecs() == null ? EMPTY_SPECS : JSON.toJSONString(dto.getSpecs()));
        target.setPrice(dto.getPrice());
        target.setStock(dto.getStock());
        if (dto.getSales() != null) {
            target.setSales(Math.max(0, dto.getSales()));
        }
        target.setImg(dto.getImg());
        target.setDeleted(0);
        target.setUpdateTime(new Date());
        productSkuDao.updateById(target);
    }

    private ProductSku toSkuEntity(Long productId, ProductSkuDto skuDto, int defaultSales) {
        ProductSku sku = new ProductSku();
        sku.setProductId(productId);
        sku.setSkuCode(skuDto.getSkuCode());
        sku.setSpecs(skuDto.getSpecs() == null ? EMPTY_SPECS : JSON.toJSONString(skuDto.getSpecs()));
        sku.setPrice(skuDto.getPrice());
        sku.setStock(skuDto.getStock() == null ? 0 : skuDto.getStock());
        sku.setSales(skuDto.getSales() == null ? defaultSales : Math.max(0, skuDto.getSales()));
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