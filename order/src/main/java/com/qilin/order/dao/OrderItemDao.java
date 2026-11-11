package com.qilin.order.dao;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.qilin.order.entity.OrderItem;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * (OrderItem)表数据库访问层
 */
public interface OrderItemDao extends BaseMapper<OrderItem> {

    /**
     * 批量插入订单明细
     */
    int insertBatch(@Param("entities") List<OrderItem> entities);

}
