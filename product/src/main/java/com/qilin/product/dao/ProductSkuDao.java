package com.qilin.product.dao;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.qilin.product.entity.ProductSku;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * (ProductSku)表数据库访问层
 */
public interface ProductSkuDao extends BaseMapper<ProductSku> {

    /**
     * 批量新增SKU(MyBatis原生foreach方法)
     *
     * @param entities SKU列表
     * @return 影响行数
     */
    int insertBatch(@Param("entities") List<ProductSku> entities);

    /**
     * 扣减SKU库存(库存不足时影响行数为0)
     *
     * @param id  SKU id
     * @param num 扣减数量
     * @return 影响行数
     */
    int reduceStock(@Param("productId") Long productId,
                    @Param("id") Long id,
                    @Param("num") Integer num);

    /**
     * 回滚SKU库存
     *
     * @param id  SKU id
     * @param num 回滚数量
     * @return 影响行数
     */
    int rollbackStock(@Param("productId") Long productId,
                      @Param("id") Long id,
                      @Param("num") Integer num);

}
