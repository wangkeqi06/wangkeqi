package com.qilin.order.service;

import com.qilin.common.constants.BizCodeEnum;
import com.qilin.common.constants.Constants.OrderStatusEnum;
import com.qilin.common.exception.BizException;
import com.qilin.common.utils.JsonData;
import com.qilin.common.constants.Constants;
import com.qilin.order.dto.AfterSaleRequest;
import com.qilin.order.dto.ShipRequest;
import com.qilin.order.feign.CouponFeignService;
import com.qilin.order.feign.PaymentFeignService;
import com.qilin.order.feign.SeckillFeignService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

@Slf4j
@Service
public class OrderLifecycleService {

    private final JdbcTemplate jdbc;
    private final CouponFeignService couponFeignService;
    private final PaymentFeignService paymentFeignService;
    private final SeckillFeignService seckillFeignService;

    public OrderLifecycleService(JdbcTemplate jdbc, CouponFeignService couponFeignService,
                                 PaymentFeignService paymentFeignService,
                                 SeckillFeignService seckillFeignService) {
        this.jdbc = jdbc;
        this.couponFeignService = couponFeignService;
        this.paymentFeignService = paymentFeignService;
        this.seckillFeignService = seckillFeignService;
    }

    @Transactional(rollbackFor = Exception.class)
    public void ship(ShipRequest request, Long operatorId) {
        if (request == null || blank(request.getOrderNo()) || blank(request.getShippingCompany())
                || blank(request.getTrackingNo())) {
            throw new BizException(400, "发货信息不完整");
        }
        Map<String, Object> order = order(request.getOrderNo());
        int status = number(order.get("status"));
        if (status == OrderStatusEnum.SHIPPED.getIndex()) {
            if (request.getTrackingNo().equals(String.valueOf(order.get("tracking_no")))) {
                return;
            }
            throw new BizException(409, "订单已经发货");
        }
        transition(OrderStatusEnum.PAID, OrderStatusEnum.SHIPPED, status);
        jdbc.update("""
                UPDATE orders SET status=?, shipping_company=?, tracking_no=?, shipped_time=NOW(), update_time=NOW()
                WHERE order_no=? AND status=?
                """, OrderStatusEnum.SHIPPED.getIndex(), request.getShippingCompany().trim(),
                request.getTrackingNo().trim(), request.getOrderNo(), OrderStatusEnum.PAID.getIndex());
        jdbc.update("INSERT INTO logistics_event(order_no, description, location) VALUES (?, ?, ?)",
                request.getOrderNo(), "商家已发货，运单号 " + request.getTrackingNo().trim(), "仓库");
        history(request.getOrderNo(), status, OrderStatusEnum.SHIPPED.getIndex(), operatorId, "管理员发货");
        notification(((Number) order.get("user_id")).longValue(), "订单已发货",
                "订单 " + request.getOrderNo() + " 已由 " + request.getShippingCompany().trim()
                        + " 发出，运单号 " + request.getTrackingNo().trim());
    }

    @Transactional(rollbackFor = Exception.class)
    public void confirmReceipt(String orderNo, Long userId) {
        Map<String, Object> order = ownOrder(orderNo, userId);
        int status = number(order.get("status"));
        if (status == OrderStatusEnum.FINISHED.getIndex()) {
            return;
        }
        transition(OrderStatusEnum.SHIPPED, OrderStatusEnum.FINISHED, status);
        jdbc.update("""
                UPDATE orders SET status=?, completed_time=NOW(), update_time=NOW()
                WHERE order_no=? AND user_id=? AND status=?
                """, OrderStatusEnum.FINISHED.getIndex(), orderNo, userId, OrderStatusEnum.SHIPPED.getIndex());
        history(orderNo, status, OrderStatusEnum.FINISHED.getIndex(), userId, "用户确认收货");
        notification(userId, "订单已完成", "订单 " + orderNo + " 已确认收货，现在可以评价商品或申请售后。");
    }

    public Map<String, Object> logistics(String orderNo, Long userId) {
        Map<String, Object> order = ownOrder(orderNo, userId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("orderNo", orderNo);
        result.put("shippingCompany", order.get("shipping_company"));
        result.put("trackingNo", order.get("tracking_no"));
        result.put("shippedTime", order.get("shipped_time"));
        result.put("events", jdbc.queryForList("""
                SELECT description, location, event_time AS eventTime
                FROM logistics_event WHERE order_no=? ORDER BY event_time DESC, id DESC
                """, orderNo));
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public String applyAfterSale(AfterSaleRequest request, Long userId) {
        validateAfterSale(request);
        List<Map<String, Object>> existingRequest = jdbc.queryForList(
                "SELECT after_sale_no FROM after_sale WHERE user_id=? AND request_id=?",
                userId, request.getRequestId());
        if (!existingRequest.isEmpty()) {
            return String.valueOf(existingRequest.get(0).get("after_sale_no"));
        }
        Map<String, Object> order = ownOrder(request.getOrderNo(), userId);
        int status = number(order.get("status"));
        if (status != OrderStatusEnum.PAID.getIndex()
                && status != OrderStatusEnum.SHIPPED.getIndex()
                && status != OrderStatusEnum.FINISHED.getIndex()) {
            throw new BizException(409, "当前订单状态不能申请售后");
        }
        BigDecimal refund = request.getRefundAmount().setScale(2, RoundingMode.HALF_UP);
        BigDecimal paid = (BigDecimal) order.get("pay_amount");
        if (refund.compareTo(BigDecimal.ZERO) <= 0 || refund.compareTo(paid) > 0) {
            throw new BizException(400, "退款金额必须大于 0 且不能超过实付金额");
        }
        String afterSaleNo = generateAfterSaleNo();
        try {
            jdbc.update("""
                    INSERT INTO after_sale(after_sale_no, request_id, order_no, user_id, type, reason,
                      description, images, refund_amount, previous_order_status, status)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0)
                    """, afterSaleNo, request.getRequestId(), request.getOrderNo(), userId,
                    request.getType(), request.getReason().trim(), request.getDescription(),
                    toJson(request.getImages()), refund, status);
        } catch (DuplicateKeyException e) {
            throw new BizException(409, "该订单已有处理中的售后申请");
        }
        jdbc.update("UPDATE orders SET status=?, update_time=NOW() WHERE order_no=? AND status=?",
                OrderStatusEnum.AFTER_SALE.getIndex(), request.getOrderNo(), status);
        history(request.getOrderNo(), status, OrderStatusEnum.AFTER_SALE.getIndex(), userId, "用户申请售后");
        notification(userId, "售后申请已提交", "售后单 " + afterSaleNo + " 正在等待管理员审核。");
        return afterSaleNo;
    }

    @Transactional(rollbackFor = Exception.class)
    public void auditAfterSale(String afterSaleNo, boolean approved, String reason, Long operatorId) {
        Map<String, Object> sale = one("SELECT * FROM after_sale WHERE after_sale_no=?", afterSaleNo);
        int status = number(sale.get("status"));
        if (status == 1 || status == 3) {
            if (approved) {
                return;
            }
            throw new BizException(409, "售后单已经通过审核");
        }
        if (status == 2 && !approved) {
            return;
        }
        if (status != 0) {
            throw new BizException(409, "售后单状态不允许审核");
        }
        int orderStatus = number(sale.get("previous_order_status"));
        String orderNo = String.valueOf(sale.get("order_no"));
        long userId = ((Number) sale.get("user_id")).longValue();
        if (approved) {
            jdbc.update("UPDATE after_sale SET status=1, audit_time=NOW() WHERE id=? AND status=0", sale.get("id"));
            jdbc.update("UPDATE orders SET status=?, update_time=NOW() WHERE order_no=?",
                    OrderStatusEnum.REFUNDING.getIndex(), orderNo);
            history(orderNo, OrderStatusEnum.AFTER_SALE.getIndex(), OrderStatusEnum.REFUNDING.getIndex(),
                    operatorId, "售后审核通过，进入退款");
            notification(userId, "售后审核通过", "售后单 " + afterSaleNo + " 已审核通过，正在处理退款。");
        } else {
            if (blank(reason)) {
                throw new BizException(400, "拒绝售后时必须填写原因");
            }
            jdbc.update("UPDATE after_sale SET status=2, reject_reason=?, audit_time=NOW() WHERE id=? AND status=0",
                    reason.trim(), sale.get("id"));
            jdbc.update("UPDATE orders SET status=?, update_time=NOW() WHERE order_no=?",
                    orderStatus, orderNo);
            history(orderNo, OrderStatusEnum.AFTER_SALE.getIndex(), orderStatus,
                    operatorId, "售后审核拒绝: " + reason.trim());
            notification(userId, "售后申请未通过", "售后单 " + afterSaleNo + " 未通过审核：" + reason.trim());
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void markRefunded(String afterSaleNo, Long operatorId) {
        Map<String, Object> sale = one("SELECT * FROM after_sale WHERE after_sale_no=?", afterSaleNo);
        if (number(sale.get("status")) == 3) {
            return;
        }
        if (number(sale.get("status")) != 1) {
            throw new BizException(409, "售后单尚未审核通过");
        }
        String orderNo = String.valueOf(sale.get("order_no"));
        Map<String, Object> order = order(orderNo);
        if (blank((String) order.get("pay_no"))) {
            throw new BizException(409, "订单缺少支付单号，无法退款");
        }
        JsonData refund = paymentFeignService.refund(
                String.valueOf(order.get("pay_no")),
                (BigDecimal) sale.get("refund_amount"),
                afterSaleNo);
        if (refund == null || refund.getCode() != Constants.BUSINESS_CODE_OK) {
            throw new BizException(502, refund == null ? "支付服务无响应" : refund.getMsg());
        }
        jdbc.update("UPDATE after_sale SET status=3, refund_time=NOW() WHERE id=? AND status=1", sale.get("id"));
        jdbc.update("""
                UPDATE orders SET status=?, refunded_time=NOW(), update_time=NOW() WHERE order_no=?
                """, OrderStatusEnum.REFUNDED.getIndex(), orderNo);
        history(orderNo, OrderStatusEnum.REFUNDING.getIndex(), OrderStatusEnum.REFUNDED.getIndex(),
                operatorId, "退款完成");
        notification(((Number) sale.get("user_id")).longValue(), "退款已完成",
                "售后单 " + afterSaleNo + " 的退款已处理完成。");
    }

    public List<Map<String, Object>> afterSales(Long userId) {
        return jdbc.queryForList("""
                SELECT after_sale_no AS afterSaleNo, order_no AS orderNo, type, reason, description,
                       refund_amount AS refundAmount, status, reject_reason AS rejectReason,
                       apply_time AS applyTime, audit_time AS auditTime, refund_time AS refundTime
                FROM after_sale WHERE user_id=? ORDER BY apply_time DESC
                """, userId);
    }

    public List<Map<String, Object>> allAfterSales() {
        return jdbc.queryForList("""
                SELECT after_sale_no AS afterSaleNo, order_no AS orderNo, user_id AS userId,
                       type, reason, description, refund_amount AS refundAmount, status,
                       reject_reason AS rejectReason, apply_time AS applyTime,
                       audit_time AS auditTime, refund_time AS refundTime
                FROM after_sale ORDER BY apply_time DESC LIMIT 200
                """);
    }

    public List<Map<String, Object>> notifications(Long userId) {
        return jdbc.queryForList("""
                SELECT id, title, content, type, read_status AS readStatus, create_time AS createTime
                FROM user_notification WHERE user_id=? ORDER BY create_time DESC LIMIT 100
                """, userId);
    }

    public void markNotificationRead(Long id, Long userId) {
        jdbc.update("UPDATE user_notification SET read_status=1 WHERE id=? AND user_id=?", id, userId);
    }

    public void verifyReviewEligibility(String orderNo, Long productId, Long userId) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT o.status FROM orders o JOIN order_item i ON i.order_id=o.id
                WHERE o.order_no=? AND o.user_id=? AND i.product_id=?
                """, orderNo, userId, productId);
        if (rows.isEmpty() || number(rows.get(0).get("status")) != OrderStatusEnum.FINISHED.getIndex()) {
            throw new BizException(403, "订单未完成或商品不属于该订单");
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public int retryCompensations() {
        List<Map<String, Object>> tasks = jdbc.queryForList("""
                SELECT * FROM order_compensation_task
                WHERE status=0 AND next_retry_time<=NOW() ORDER BY id LIMIT 50
                """);
        int completed = 0;
        for (Map<String, Object> task : tasks) {
            String action = String.valueOf(task.get("action"));
            String orderNo = String.valueOf(task.get("order_no"));
            try {
                if ("USE".equals(action)) {
                    requireSuccess(couponFeignService.use(orderNo));
                } else if ("RELEASE".equals(action)) {
                    requireSuccess(couponFeignService.release(orderNo));
                } else if ("SEC_RELEASE".equals(action)) {
                    requireSuccess(seckillFeignService.releaseOrder(orderNo));
                }
                jdbc.update("UPDATE order_compensation_task SET status=1 WHERE id=?", task.get("id"));
                completed += 1;
            } catch (Exception e) {
                int retry = number(task.get("retry_count")) + 1;
                jdbc.update("""
                        UPDATE order_compensation_task
                        SET retry_count=?, status=?, next_retry_time=DATE_ADD(NOW(), INTERVAL ? MINUTE), last_error=?
                        WHERE id=?
                        """, retry, retry >= 5 ? 2 : 0, Math.min(60, retry * 2),
                        String.valueOf(e.getMessage()), task.get("id"));
                log.warn("订单补偿重试失败 orderNo={}, action={}, retry={}", orderNo, action, retry);
            }
        }
        return completed;
    }

    private Map<String, Object> order(String orderNo) {
        return one("SELECT * FROM orders WHERE order_no=?", orderNo);
    }

    private Map<String, Object> ownOrder(String orderNo, Long userId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM orders WHERE order_no=? AND user_id=?", orderNo, userId);
        if (rows.isEmpty()) {
            throw new BizException(BizCodeEnum.ORDER_NOT_EXIST);
        }
        return rows.get(0);
    }

    private Map<String, Object> one(String sql, Object... args) {
        List<Map<String, Object>> rows = jdbc.queryForList(sql, args);
        if (rows.isEmpty()) {
            throw new BizException(404, "记录不存在");
        }
        return rows.get(0);
    }

    private void transition(OrderStatusEnum from, OrderStatusEnum to, int actual) {
        if (actual != from.getIndex()) {
            throw new BizException(409, "订单当前状态为 " + statusName(actual) + "，不能执行该操作");
        }
        OrderStateMachine.requireTransition(from, to);
    }

    private void requireSuccess(JsonData result) {
        if (result == null || result.getCode() != Constants.BUSINESS_CODE_OK) {
            throw new IllegalStateException(result == null ? "补偿调用返回为空" : result.getMsg());
        }
    }

    private void history(String orderNo, int from, int to, Long operatorId, String reason) {
        jdbc.update("""
                INSERT INTO order_status_history(order_no, from_status, to_status, operator_id, reason)
                VALUES (?, ?, ?, ?, ?)
                """, orderNo, from, to, operatorId, reason);
    }

    private void notification(Long userId, String title, String content) {
        jdbc.update("INSERT INTO user_notification(user_id, title, content) VALUES (?, ?, ?)",
                userId, title, content);
    }

    private void validateAfterSale(AfterSaleRequest request) {
        if (request == null || blank(request.getRequestId()) || blank(request.getOrderNo())
                || blank(request.getType()) || blank(request.getReason())
                || request.getRefundAmount() == null) {
            throw new BizException(400, "售后申请参数不完整");
        }
        if (request.getReason().trim().length() > 200
                || (request.getDescription() != null && request.getDescription().length() > 1000)) {
            throw new BizException(400, "售后原因或描述过长");
        }
    }

    private String generateAfterSaleNo() {
        return "AS" + new SimpleDateFormat("yyyyMMddHHmmss").format(new Date())
                + String.format("%04d", ThreadLocalRandom.current().nextInt(10000));
    }

    private String statusName(int status) {
        for (OrderStatusEnum statusEnum : OrderStatusEnum.values()) {
            if (statusEnum.getIndex() == status) {
                return statusEnum.getName();
            }
        }
        return "未知";
    }

    private int number(Object value) {
        return value instanceof Number number ? number.intValue() : Integer.parseInt(String.valueOf(value));
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private String toJson(List<String> values) {
        if (values == null || values.isEmpty()) {
            return "[]";
        }
        return values.stream().filter(value -> value != null && !value.isBlank()).limit(6)
                .map(value -> "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"")
                .reduce((left, right) -> left + "," + right).map(value -> "[" + value + "]").orElse("[]");
    }
}
