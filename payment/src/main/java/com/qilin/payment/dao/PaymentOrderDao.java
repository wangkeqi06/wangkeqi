package com.qilin.payment.dao;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.qilin.payment.entity.PaymentOrder;

/**
 * 支付单数据库访问层
 *
 * 只继承 BaseMapper 就够了：增删改查都由 MyBatis-Plus 生成，
 * 没有复杂 SQL 就不用写 XML。
 */
public interface PaymentOrderDao extends BaseMapper<PaymentOrder> {
}
