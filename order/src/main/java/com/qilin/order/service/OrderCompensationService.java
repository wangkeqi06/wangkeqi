package com.qilin.order.service;

import cn.hutool.core.util.StrUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

@Slf4j
@Service
public class OrderCompensationService {

    private final JdbcTemplate jdbc;

    public OrderCompensationService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public void record(String orderNo, String taskKey, String action, Long productId,
                       Long skuId, Integer quantity, String reference,
                       BigDecimal amount, String error) {
        try {
            jdbc.update("""
                    INSERT IGNORE INTO order_compensation_task
                      (order_no, task_key, action, product_id, sku_id, quantity,
                       reference, amount, last_error)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, orderNo, taskKey, action, productId, skuId, quantity,
                    reference, amount, StrUtil.maxLength(error, 1000));
        } catch (Exception e) {
            // 这里不能把异常抛出去打断主流程（调用方都在 catch 块里做最后一道兜底），
            // 但绝对不能静默：补偿写不进去意味着"钱的兜底网"破了，必须能被告警抓到。
            // 统一用 [COMPENSATION_LOST] 前缀，方便日志平台直接配关键字告警。
            log.error("[COMPENSATION_LOST] 写入订单补偿任务失败 orderNo={}, taskKey={}, action={}",
                    orderNo, taskKey, action, e);
        }
    }
}
