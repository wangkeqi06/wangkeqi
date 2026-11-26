package com.qilin.product.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import com.qilin.product.dto.ProductDto;
import com.qilin.product.dto.ProductQuery;
import com.qilin.product.entity.Product;
import com.qilin.product.vo.ProductDetailVo;
import com.qilin.product.vo.ProductVo;

/**
 * (Product)表服务接口
 */
public interface ProductService extends IService<Product> {

    /**
     * 前台商品列表,只查上架商品
     */
    IPage<ProductVo> pageList(ProductQuery query);

    /**
     * 后台商品列表,可按状态过滤
     */
    IPage<ProductVo> pageForAdmin(ProductQuery query);

    /**
     * 商品详情,包含SKU列表
     */
    ProductDetailVo detail(Long id);

    /**
     * 后台商品详情，可查看下架商品但不会污染前台缓存。
     */
    ProductDetailVo adminDetail(Long id);

    /**
     * 新增商品(含SKU)
     */
    Long saveProduct(ProductDto dto);

    /**
     * 修改商品(含SKU,整体覆盖)
     */
    boolean updateProduct(ProductDto dto);

    /**
     * 上下架
     */
    boolean changeStatus(Long id, Integer status);

    /**
     * 删除商品(同时删除SKU)
     */
    boolean deleteProduct(Long id);

    /**
     * 扣减库存,供订单服务调用
     */
    boolean reduceStock(Long productId, Long skuId, Integer num);

    boolean reduceStock(Long productId, Long skuId, Integer num, String operationKey);

    /**
     * 回滚库存,供订单服务调用
     */
    boolean rollbackStock(Long productId, Long skuId, Integer num);

    boolean rollbackStock(Long productId, Long skuId, Integer num, String operationKey);

}
