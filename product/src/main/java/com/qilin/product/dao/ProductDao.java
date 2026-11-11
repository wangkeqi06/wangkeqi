package com.qilin.product.dao;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.qilin.product.entity.Product;
import org.apache.ibatis.annotations.Param;

/**
 * (Product)表数据库访问层
 */
public interface ProductDao extends BaseMapper<Product> {

    /**
     * 扣减商品总库存(库存不足时影响行数为0)
     *
     * @param id  商品id
     * @param num 扣减数量
     * @return 影响行数
     */
    int reduceStock(@Param("id") Long id, @Param("num") Integer num);

    /**
     * 回滚商品总库存
     *
     * @param id  商品id
     * @param num 回滚数量
     * @return 影响行数
     */
    int rollbackStock(@Param("id") Long id, @Param("num") Integer num);

}
