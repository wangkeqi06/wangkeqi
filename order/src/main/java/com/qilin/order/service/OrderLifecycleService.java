package com.qilin.order.service;

import cn.hutool.core.util.StrUtil;
import com.qilin.common.constants.BizCodeEnum;
import com.qilin.common.constants.Constants;
import com.qilin.common.constants.Constants.OrderStatusEnum;
import com.qilin.common.exception.BizException;
import com.qilin.common.utils.JsonData;
import com.qilin.order.dto.AfterSaleItemRequest;
import com.qilin.order.dto.AfterSaleRequest;
import com.qilin.order.dto.LogisticsEventRequest;
import com.qilin.order.dto.PointsChangeDto;
import com.qilin.order.dto.ShipRequest;
import com.qilin.order.feign.CouponFeignService;
import com.qilin.order.feign.PaymentFeignService;
import com.qilin.order.feign.ProductFeignService;
import com.qilin.order.feign.SeckillFeignService;
import com.qilin.order.feign.UserFeignService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

@Slf4j
@Service
public class OrderLifecycleService {

    private static final int SALE_PENDING = 0;
    private static final int SALE_APPROVED = 1;
    private static final int SALE_REJECTED = 2;
    private static final int SALE_REFUNDED = 3;
    private static final int SALE_RETURNING = 4;
    private static final int SALE_RETURN_RECEIVED = 5;

    private final JdbcTemplate jdbc;
    private final CouponFeignService couponFeignService;
    private final PaymentFeignService paymentFeignService;
    private final SeckillFeignService seckillFeignService;
    private final ProductFeignService productFeignService;
    private final UserFeignService userFeignService;
    private final OrderCompensationService compensationService;

    public OrderLifecycleService(JdbcTemplate jdbc,
                                 CouponFeignService couponFeignService,
                                 PaymentFeignService paymentFeignService,
                                 SeckillFeignService seckillFeignService,
                                 ProductFeignService productFeignService,
                                 UserFeignService userFeignService,
                                 OrderCompensationService compensationService) {
        this.jdbc = jdbc;
        this.couponFeignService = couponFeignService;
        this.paymentFeignService = paymentFeignService;
        this.seckillFeignService = seckillFeignService;
        this.productFeignService = productFeignService;
        this.userFeignService = userFeignService;
        this.compensationService = compensationService;
    }

    @Transactional(rollbackFor = Exception.class)
    public void ship(ShipRequest request, Long operatorId) {
        if (request == null || blank(request.getOrderNo()) || blank(request.getShippingCompany())
                || blank(request.getTrackingNo())) {
            throw new BizException(400, "发货信息不完整");
        }
        Map<String, Object> order = order(request.getOrderNo());
        int status = number(order.get("status"));
        if (status == OrderStatusEnum.SHIPPED.getIndex()
                && request.getTrackingNo().trim().equals(String.valueOf(order.get("tracking_no")))) {
            return;
        }
        transition(OrderStatusEnum.PAID, OrderStatusEnum.SHIPPED, status);
        int changed = jdbc.update("""
                UPDATE orders
                SET status=?, shipping_company=?, tracking_no=?, shipped_time=NOW(), update_time=NOW()
                WHERE order_no=? AND status=?
                """, OrderStatusEnum.SHIPPED.getIndex(), request.getShippingCompany().trim(),
                request.getTrackingNo().trim(), request.getOrderNo(),
                OrderStatusEnum.PAID.getIndex());
        requireChanged(changed, "订单状态已变化，不能重复发货");
        jdbc.update("INSERT INTO logistics_event(order_no, description, location) VALUES (?, ?, ?)",
                request.getOrderNo(), "商家已发货，运单号 " + request.getTrackingNo().trim(), "仓库");
        history(request.getOrderNo(), status, OrderStatusEnum.SHIPPED.getIndex(),
                operatorId, "管理员发货");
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
        int changed = jdbc.update("""
                UPDATE orders SET status=?, completed_time=NOW(), update_time=NOW()
                WHERE order_no=? AND user_id=? AND status=?
                """, OrderStatusEnum.FINISHED.getIndex(), orderNo, userId,
                OrderStatusEnum.SHIPPED.getIndex());
        requireChanged(changed, "订单状态已变化，不能重复确认收货");
        history(orderNo, status, OrderStatusEnum.FINISHED.getIndex(), userId, "用户确认收货");
        notification(userId, "订单已完成",
                "订单 " + orderNo + " 已确认收货，现在可以评价商品或申请售后。");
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
    public void addLogisticsEvent(LogisticsEventRequest request, Long operatorId) {
        if (request == null || blank(request.getOrderNo()) || blank(request.getDescription())) {
            throw new BizException(400, "物流轨迹信息不完整");
        }
        String description = request.getDescription().trim();
        String location = trimToNull(request.getLocation());
        if (description.length() > 255 || (location != null && location.length() > 128)) {
            throw new BizException(400, "物流轨迹内容过长");
        }
        Map<String, Object> order = oneForUpdate(
                "SELECT * FROM orders WHERE order_no=?", request.getOrderNo());
        if (order.get("shipped_time") == null) {
            throw new BizException(409, "订单尚未发货，不能录入物流轨迹");
        }
        jdbc.update("""
                INSERT INTO logistics_event(order_no, description, location)
                VALUES (?, ?, ?)
                """, request.getOrderNo(), description, location);
        notification(((Number) order.get("user_id")).longValue(), "物流状态更新",
                "订单 " + request.getOrderNo() + "：" + description
                        + (location == null ? "" : "（" + location + "）"));
        log.info("管理员录入物流轨迹 orderNo={}, operatorId={}, description={}",
                request.getOrderNo(), operatorId, description);
    }

    @Transactional(rollbackFor = Exception.class)
    public String applyAfterSale(AfterSaleRequest request, Long userId) {
        validateAfterSale(request);
        List<Map<String, Object>> existingRequest = jdbc.queryForList("""
                SELECT after_sale_no FROM after_sale WHERE user_id=? AND request_id=?
                """, userId, request.getRequestId());
        if (!existingRequest.isEmpty()) {
            return String.valueOf(existingRequest.get(0).get("after_sale_no"));
        }
        Map<String, Object> order = oneForUpdate(
                "SELECT * FROM orders WHERE order_no=? AND user_id=?", request.getOrderNo(), userId);
        int status = number(order.get("status"));
        if (!List.of(OrderStatusEnum.PAID.getIndex(), OrderStatusEnum.SHIPPED.getIndex(),
                OrderStatusEnum.FINISHED.getIndex(),
                OrderStatusEnum.PARTIALLY_REFUNDED.getIndex()).contains(status)) {
            throw new BizException(409, "当前订单状态不能申请售后");
        }
        String type = request.getType().toUpperCase();
        if (!type.equals("REFUND") && !type.equals("RETURN")) {
            throw new BizException(400, "售后类型仅支持仅退款或退货退款");
        }
        if (type.equals("REFUND") && status != OrderStatusEnum.PAID.getIndex()
                && request.getItems() != null && !request.getItems().isEmpty()) {
            throw new BizException(400, "已发货订单请选择退货退款以完成退货入库");
        }
        if (type.equals("RETURN") && status == OrderStatusEnum.PAID.getIndex()) {
            throw new BizException(400, "未发货订单无需退货，请选择仅退款");
        }
        List<Map<String, Object>> active = jdbc.queryForList("""
                SELECT after_sale_no FROM after_sale
                WHERE order_no=? AND status IN (0,1,4,5) FOR UPDATE
                """, request.getOrderNo());
        if (!active.isEmpty()) {
            throw new BizException(409, "该订单已有处理中的售后申请");
        }

        BigDecimal refund = request.getRefundAmount().setScale(2, RoundingMode.HALF_UP);
        BigDecimal paid = decimal(order.get("pay_amount"));
        BigDecimal reserved = jdbc.queryForObject("""
                SELECT COALESCE(SUM(refund_amount),0) FROM after_sale
                WHERE order_no=? AND status IN (1,3,4,5)
                """, BigDecimal.class, request.getOrderNo());
        reserved = reserved == null ? BigDecimal.ZERO : reserved;
        if (refund.compareTo(BigDecimal.ZERO) <= 0 || reserved.add(refund).compareTo(paid) > 0) {
            throw new BizException(400, "退款金额必须大于 0，且累计退款不能超过实付金额");
        }

        List<SaleItem> saleItems = resolveSaleItems(request, order, type);
        String afterSaleNo = generateAfterSaleNo();
        String refundNo = "RF-" + afterSaleNo;
        try {
            jdbc.update("""
                    INSERT INTO after_sale
                      (after_sale_no, refund_no, request_id, order_no, user_id, type, reason,
                       description, images, return_shipping_company, return_tracking_no,
                       refund_amount, previous_order_status, status)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0)
                    """, afterSaleNo, refundNo, request.getRequestId(), request.getOrderNo(),
                    userId, type, request.getReason().trim(), request.getDescription(),
                    toJson(request.getImages()), trimToNull(request.getReturnShippingCompany()),
                    trimToNull(request.getReturnTrackingNo()), refund, status);
        } catch (DuplicateKeyException e) {
            throw new BizException(409, "该订单已有处理中的售后申请");
        }
        Long afterSaleId = jdbc.queryForObject(
                "SELECT id FROM after_sale WHERE after_sale_no=?", Long.class, afterSaleNo);
        for (SaleItem item : saleItems) {
            jdbc.update("""
                    INSERT INTO after_sale_item
                      (after_sale_id, order_item_id, product_id, sku_id, quantity)
                    VALUES (?, ?, ?, ?, ?)
                    """, afterSaleId, item.orderItemId(), item.productId(),
                    item.skuId(), item.quantity());
        }
        int orderChanged = jdbc.update("""
                UPDATE orders SET status=?, update_time=NOW()
                WHERE order_no=? AND status=?
                """, OrderStatusEnum.AFTER_SALE.getIndex(), request.getOrderNo(), status);
        requireChanged(orderChanged, "订单状态已变化，请刷新后重试");
        history(request.getOrderNo(), status, OrderStatusEnum.AFTER_SALE.getIndex(),
                userId, "用户申请售后");
        notification(userId, "售后申请已提交",
                "售后单 " + afterSaleNo + " 正在等待管理员审核。");
        return afterSaleNo;
    }

    @Transactional(rollbackFor = Exception.class)
    public void submitReturnShipping(String afterSaleNo, String company,
                                     String trackingNo, Long userId) {
        if (blank(company) || blank(trackingNo)) {
            throw new BizException(400, "退货运单信息不完整");
        }
        Map<String, Object> sale = oneForUpdate("""
                SELECT * FROM after_sale WHERE after_sale_no=? AND user_id=?
                """, afterSaleNo, userId);
        int status = number(sale.get("status"));
        if (status == SALE_RETURN_RECEIVED || status == SALE_REFUNDED) {
            return;
        }
        if (status != SALE_RETURNING) {
            throw new BizException(409, "售后单当前状态不能提交退货运单");
        }
        int changed = jdbc.update("""
                UPDATE after_sale
                SET return_shipping_company=?, return_tracking_no=?, update_time=NOW()
                WHERE id=? AND status=?
                """, company.trim(), trackingNo.trim(), sale.get("id"), SALE_RETURNING);
        requireChanged(changed, "售后状态已变化，请刷新后重试");
        jdbc.update("INSERT INTO logistics_event(order_no, description, location) VALUES (?, ?, ?)",
                sale.get("order_no"), "买家已寄回，退货运单 " + trackingNo.trim(), "买家");
        notification(userId, "退货运单已提交",
                "售后单 " + afterSaleNo + " 等待商家确认退货入库。");
    }

    @Transactional(rollbackFor = Exception.class)
    public void returnReceived(String afterSaleNo, Long operatorId) {
        Map<String, Object> sale = oneForUpdate(
                "SELECT * FROM after_sale WHERE after_sale_no=?", afterSaleNo);
        if (!"RETURN".equals(String.valueOf(sale.get("type")))) {
            throw new BizException(400, "该售后单不是退货退款");
        }
        int status = number(sale.get("status"));
        if (status == SALE_RETURN_RECEIVED) {
            restoreInventory(sale);
            return;
        }
        if (status != SALE_RETURNING) {
            throw new BizException(409, "售后单尚未进入退货中");
        }
        if (blank((String) sale.get("return_tracking_no"))) {
            throw new BizException(409, "买家尚未提交退货运单");
        }
        int saleChanged = jdbc.update("""
                UPDATE after_sale SET status=?, returned_time=NOW(), update_time=NOW()
                WHERE id=? AND status=?
                """, SALE_RETURN_RECEIVED, sale.get("id"), SALE_RETURNING);
        requireChanged(saleChanged, "售后状态已变化，请刷新后重试");
        int orderChanged = jdbc.update("""
                UPDATE orders SET status=?, update_time=NOW()
                WHERE order_no=? AND status=?
                """, OrderStatusEnum.REFUNDING.getIndex(), sale.get("order_no"),
                OrderStatusEnum.RETURNING.getIndex());
        requireChanged(orderChanged, "订单状态已变化，不能确认退货入库");
        history(String.valueOf(sale.get("order_no")), OrderStatusEnum.RETURNING.getIndex(),
                OrderStatusEnum.REFUNDING.getIndex(), operatorId, "退货签收并入库");
        jdbc.update("INSERT INTO logistics_event(order_no, description, location) VALUES (?, ?, ?)",
                sale.get("order_no"), "商家已签收退货并完成入库", "仓库");
        restoreInventory(sale);
        notification(((Number) sale.get("user_id")).longValue(), "退货已入库",
                "售后单 " + afterSaleNo + " 已签收入库，退款处理中。");
    }

    @Transactional(rollbackFor = Exception.class)
    public void auditAfterSale(String afterSaleNo, boolean approved, String reason, Long operatorId) {
        Map<String, Object> sale = oneForUpdate(
                "SELECT * FROM after_sale WHERE after_sale_no=?", afterSaleNo);
        int status = number(sale.get("status"));
        if (approved && (status == SALE_APPROVED || status == SALE_RETURNING
                || status == SALE_RETURN_RECEIVED || status == SALE_REFUNDED)) {
            return;
        }
        if (!approved && status == SALE_REJECTED) {
            return;
        }
        if (status != SALE_PENDING) {
            throw new BizException(409, "售后单状态不允许审核");
        }
        String orderNo = String.valueOf(sale.get("order_no"));
        int previousOrderStatus = number(sale.get("previous_order_status"));
        long userId = ((Number) sale.get("user_id")).longValue();
        if (approved) {
            boolean returnFlow = "RETURN".equals(String.valueOf(sale.get("type")));
            int saleNext = returnFlow ? SALE_RETURNING : SALE_APPROVED;
            OrderStatusEnum orderNext = returnFlow
                    ? OrderStatusEnum.RETURNING : OrderStatusEnum.REFUNDING;
            int saleChanged = jdbc.update("""
                    UPDATE after_sale SET status=?, audit_time=NOW(), update_time=NOW()
                    WHERE id=? AND status=0
                    """, saleNext, sale.get("id"));
            requireChanged(saleChanged, "售后单已由其他请求处理");
            int orderChanged = jdbc.update("""
                    UPDATE orders SET status=?, update_time=NOW()
                    WHERE order_no=? AND status=?
                    """, orderNext.getIndex(), orderNo, OrderStatusEnum.AFTER_SALE.getIndex());
            requireChanged(orderChanged, "订单状态已变化，不能审核售后");
            history(orderNo, OrderStatusEnum.AFTER_SALE.getIndex(), orderNext.getIndex(),
                    operatorId, returnFlow ? "售后退货审核通过" : "售后仅退款审核通过");
            notification(userId, "售后审核通过", returnFlow
                    ? "售后单 " + afterSaleNo + " 已通过，请填写退货运单。"
                    : "售后单 " + afterSaleNo + " 已通过，正在处理退款。");
            return;
        }
        if (blank(reason)) {
            throw new BizException(400, "拒绝售后时必须填写原因");
        }
        int saleChanged = jdbc.update("""
                UPDATE after_sale
                SET status=?, reject_reason=?, audit_time=NOW(), update_time=NOW()
                WHERE id=? AND status=0
                """, SALE_REJECTED, reason.trim(), sale.get("id"));
        requireChanged(saleChanged, "售后单已由其他请求处理");
        int orderChanged = jdbc.update("""
                UPDATE orders SET status=?, update_time=NOW()
                WHERE order_no=? AND status=?
                """, previousOrderStatus, orderNo, OrderStatusEnum.AFTER_SALE.getIndex());
        requireChanged(orderChanged, "订单状态已变化，不能拒绝售后");
        history(orderNo, OrderStatusEnum.AFTER_SALE.getIndex(), previousOrderStatus,
                operatorId, "售后审核拒绝: " + reason.trim());
        notification(userId, "售后申请未通过",
                "售后单 " + afterSaleNo + " 未通过审核：" + reason.trim());
    }

    @Transactional(rollbackFor = Exception.class)
    public void markRefunded(String afterSaleNo, Long operatorId) {
        Map<String, Object> sale = oneForUpdate(
                "SELECT * FROM after_sale WHERE after_sale_no=?", afterSaleNo);
        int saleStatus = number(sale.get("status"));
        if (saleStatus == SALE_REFUNDED) {
            return;
        }
        boolean returnFlow = "RETURN".equals(String.valueOf(sale.get("type")));
        int expectedSaleStatus = returnFlow ? SALE_RETURN_RECEIVED : SALE_APPROVED;
        if (saleStatus != expectedSaleStatus) {
            throw new BizException(409, returnFlow
                    ? "退货尚未签收入库，不能退款" : "售后单尚未审核通过");
        }
        String orderNo = String.valueOf(sale.get("order_no"));
        Map<String, Object> order = oneForUpdate(
                "SELECT * FROM orders WHERE order_no=?", orderNo);
        if (blank((String) order.get("pay_no"))) {
            throw new BizException(409, "订单缺少支付单号，无法退款");
        }
        restoreInventoryIfNeeded(sale);

        JsonData response = paymentFeignService.refund(
                String.valueOf(order.get("pay_no")),
                decimal(sale.get("refund_amount")),
                String.valueOf(sale.get("refund_no")));
        checkResult(response);
        Map<String, Object> refund = toMap(response);
        BigDecimal refundedAmount = decimal(refund.get("refundedAmount"));
        boolean fullyRefunded = Boolean.TRUE.equals(refund.get("fullyRefunded"));

        int saleChanged = jdbc.update("""
                UPDATE after_sale SET status=?, refund_time=NOW(), update_time=NOW()
                WHERE id=? AND status=?
                """, SALE_REFUNDED, sale.get("id"), expectedSaleStatus);
        requireChanged(saleChanged, "售后单已由其他请求处理");
        OrderStatusEnum nextStatus = fullyRefunded
                ? OrderStatusEnum.REFUNDED : OrderStatusEnum.PARTIALLY_REFUNDED;
        int orderChanged = jdbc.update("""
                UPDATE orders
                SET status=?, refunded_amount=?, refunded_time=NOW(), update_time=NOW()
                WHERE order_no=? AND status=?
                """, nextStatus.getIndex(), refundedAmount, orderNo,
                OrderStatusEnum.REFUNDING.getIndex());
        requireChanged(orderChanged, "订单状态已变化，不能完成退款");
        history(orderNo, OrderStatusEnum.REFUNDING.getIndex(), nextStatus.getIndex(),
                operatorId, fullyRefunded ? "全额退款完成" : "部分退款完成");
        if (fullyRefunded) {
            restoreFullRefundBenefits(order);
        }
        notification(((Number) sale.get("user_id")).longValue(),
                fullyRefunded ? "退款已完成" : "部分退款已完成",
                "售后单 " + afterSaleNo + " 的退款已处理完成，累计退款 "
                        + refundedAmount.toPlainString() + " 元。");
        log.info("售后退款完成 orderNo={}, afterSaleNo={}, refunded={}, fully={}",
                orderNo, afterSaleNo, refundedAmount, fullyRefunded);
    }

    public List<Map<String, Object>> afterSales(Long userId) {
        return jdbc.queryForList("""
                SELECT after_sale_no AS afterSaleNo, order_no AS orderNo, type, reason,
                       description, refund_amount AS refundAmount, status,
                       reject_reason AS rejectReason, return_shipping_company AS returnShippingCompany,
                       return_tracking_no AS returnTrackingNo, apply_time AS applyTime,
                       audit_time AS auditTime, returned_time AS returnedTime,
                       refund_time AS refundTime
                FROM after_sale WHERE user_id=? ORDER BY apply_time DESC
                """, userId);
    }

    public List<Map<String, Object>> allAfterSales() {
        return jdbc.queryForList("""
                SELECT after_sale_no AS afterSaleNo, order_no AS orderNo, user_id AS userId,
                       type, reason, description, refund_amount AS refundAmount, status,
                       reject_reason AS rejectReason, return_shipping_company AS returnShippingCompany,
                       return_tracking_no AS returnTrackingNo, apply_time AS applyTime,
                       audit_time AS auditTime, returned_time AS returnedTime,
                       refund_time AS refundTime
                FROM after_sale ORDER BY apply_time DESC LIMIT 200
                """);
    }

    public List<Map<String, Object>> notifications(Long userId) {
        return jdbc.queryForList("""
                SELECT id, title, content, type, read_status AS readStatus,
                       create_time AS createTime
                FROM user_notification WHERE user_id=?
                ORDER BY create_time DESC LIMIT 100
                """, userId);
    }

    public void markNotificationRead(Long id, Long userId) {
        jdbc.update("UPDATE user_notification SET read_status=1 WHERE id=? AND user_id=?",
                id, userId);
    }

    public void verifyReviewEligibility(String orderNo, Long productId, Long userId) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT o.status FROM orders o JOIN order_item i ON i.order_id=o.id
                WHERE o.order_no=? AND o.user_id=? AND i.product_id=?
                """, orderNo, userId, productId);
        if (rows.isEmpty() || !List.of(OrderStatusEnum.FINISHED.getIndex(),
                OrderStatusEnum.PARTIALLY_REFUNDED.getIndex())
                .contains(number(rows.get(0).get("status")))) {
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
                switch (action) {
                    case "USE" -> checkResult(couponFeignService.use(orderNo));
                    case "RELEASE" -> checkResult(couponFeignService.release(orderNo));
                    case "COUPON_RESTORE" -> checkResult(couponFeignService.restore(orderNo));
                    case "SEC_RELEASE" -> checkResult(seckillFeignService.releaseOrder(orderNo));
                    case "STOCK_RESTORE" -> retryStockRestore(task);
                    case "CART_CLEAN" -> retryCartClean(task);
                    case "LATE_REFUND" -> retryLateRefund(task);
                    case "POINTS_REFUND" -> retryPointsRefund(task);
                    case "POINTS_AWARD" -> retryPointsAward(task);
                    case "POINTS_REVERSE_AWARD" -> retryReverseAward(task);
                    default -> throw new IllegalStateException("未知补偿动作 " + action);
                }
                jdbc.update("UPDATE order_compensation_task SET status=2, last_error=NULL WHERE id=?",
                        task.get("id"));
                completed++;
            } catch (Exception e) {
                int retry = number(task.get("retry_count")) + 1;
                jdbc.update("""
                        UPDATE order_compensation_task
                        SET retry_count=?, status=?, next_retry_time=DATE_ADD(NOW(), INTERVAL ? MINUTE),
                            last_error=?
                        WHERE id=?
                        """, retry, retry >= 5 ? 4 : 0, Math.min(60, retry * 2),
                        StrUtil.maxLength(e.getMessage(), 1000), task.get("id"));
                log.warn("订单补偿重试失败 orderNo={}, action={}, retry={}",
                        orderNo, action, retry);
            }
        }
        return completed;
    }

    private void retryStockRestore(Map<String, Object> task) {
        checkResult(productFeignService.rollbackStock(
                ((Number) task.get("product_id")).longValue(),
                ((Number) task.get("sku_id")).longValue(),
                ((Number) task.get("quantity")).intValue(),
                String.valueOf(task.get("reference"))));
        String reference = String.valueOf(task.get("reference"));
        if (reference.startsWith("after-sale-return:")) {
            List<Map<String, Object>> items = jdbc.queryForList("""
                    SELECT asi.id, asi.after_sale_id
                    FROM after_sale_item asi JOIN after_sale a ON a.id=asi.after_sale_id
                    WHERE CONCAT('after-sale-return:', a.after_sale_no, ':', asi.sku_id)=?
                    """, reference);
            for (Map<String, Object> item : items) {
                jdbc.update("UPDATE after_sale_item SET inventory_restocked=1 WHERE id=?",
                        item.get("id"));
                Integer remaining = jdbc.queryForObject("""
                        SELECT COUNT(*) FROM after_sale_item
                        WHERE after_sale_id=? AND inventory_restocked=0
                        """, Integer.class, item.get("after_sale_id"));
                if (remaining != null && remaining == 0) {
                    jdbc.update("""
                            UPDATE after_sale SET inventory_restocked=1 WHERE id=?
                            """, item.get("after_sale_id"));
                }
            }
        }
    }

    private void retryCartClean(Map<String, Object> task) {
        String orderNo = String.valueOf(task.get("order_no"));
        Map<String, Object> order = order(orderNo);
        checkResult(productFeignService.removePurchasedCart(
                ((Number) order.get("user_id")).longValue(),
                ((Number) task.get("product_id")).longValue(),
                ((Number) task.get("sku_id")).longValue()));
    }

    private void retryLateRefund(Map<String, Object> task) {
        checkResult(paymentFeignService.refund(
                String.valueOf(task.get("reference")),
                decimal(task.get("amount")),
                "LATE-PAY-" + task.get("order_no")));
    }

    private void retryPointsRefund(Map<String, Object> task) {
        Map<String, Object> order = order(String.valueOf(task.get("order_no")));
        if (order.get("points_used") == null || number(order.get("points_used")) <= 0) {
            return;
        }
        checkResult(userFeignService.changePoints(new PointsChangeDto(
                ((Number) order.get("user_id")).longValue(), number(order.get("points_used")),
                "ORDER_REFUND", String.valueOf(task.get("reference")), "补偿返还抵扣积分")));
    }

    private void retryPointsAward(Map<String, Object> task) {
        Map<String, Object> order = order(String.valueOf(task.get("order_no")));
        int points = decimal(order.get("pay_amount")).setScale(0, RoundingMode.DOWN).intValue();
        if (points > 0) {
            checkResult(userFeignService.changePoints(new PointsChangeDto(
                    ((Number) order.get("user_id")).longValue(), points,
                    "ORDER_AWARD", String.valueOf(order.get("order_no")), "补偿下单积分")));
        }
    }

    private void retryReverseAward(Map<String, Object> task) {
        Map<String, Object> order = order(String.valueOf(task.get("order_no")));
        int points = decimal(order.get("pay_amount")).setScale(0, RoundingMode.DOWN).intValue();
        if (points > 0) {
            checkResult(userFeignService.changePoints(new PointsChangeDto(
                    ((Number) order.get("user_id")).longValue(), points,
                    "ORDER_REVERSE_AWARD", String.valueOf(order.get("order_no")),
                    "全额退款冲正下单奖励")));
        }
    }

    private List<SaleItem> resolveSaleItems(AfterSaleRequest request,
                                            Map<String, Object> order, String type) {
        Map<Long, Map<String, Object>> orderItems = new HashMap<>();
        for (Map<String, Object> row : jdbc.queryForList("""
                SELECT id, product_id, sku_id, num FROM order_item WHERE order_id=?
                """, order.get("id"))) {
            orderItems.put(((Number) row.get("id")).longValue(), row);
        }
        List<AfterSaleItemRequest> requested = request.getItems();
        if (requested == null || requested.isEmpty()) {
            if (type.equals("REFUND")
                    && number(order.get("status")) == OrderStatusEnum.PAID.getIndex()
                    && decimal(request.getRefundAmount()).compareTo(decimal(order.get("pay_amount"))) == 0) {
                return orderItems.values().stream()
                        .map(row -> new SaleItem(((Number) row.get("id")).longValue(),
                                ((Number) row.get("product_id")).longValue(),
                                ((Number) row.get("sku_id")).longValue(),
                                number(row.get("num"))))
                        .toList();
            }
            if (type.equals("RETURN")) {
                throw new BizException(400, "退货退款必须选择退货商品和数量");
            }
            return List.of();
        }
        List<SaleItem> result = new ArrayList<>();
        for (AfterSaleItemRequest item : requested) {
            if (item == null || item.getOrderItemId() == null || item.getQuantity() == null
                    || item.getQuantity() <= 0) {
                throw new BizException(400, "售后商品参数不完整");
            }
            Map<String, Object> row = orderItems.get(item.getOrderItemId());
            if (row == null) {
                throw new BizException(400, "售后商品不属于该订单");
            }
            Integer used = jdbc.queryForObject("""
                    SELECT COALESCE(SUM(asi.quantity),0)
                    FROM after_sale_item asi JOIN after_sale a ON a.id=asi.after_sale_id
                    WHERE asi.order_item_id=? AND a.status IN (1,3,4,5)
                    """, Integer.class, item.getOrderItemId());
            if ((used == null ? 0 : used) + item.getQuantity() > number(row.get("num"))) {
                throw new BizException(400, "售后数量超过可申请数量");
            }
            result.add(new SaleItem(item.getOrderItemId(),
                    ((Number) row.get("product_id")).longValue(),
                    ((Number) row.get("sku_id")).longValue(), item.getQuantity()));
        }
        return result;
    }

    private void restoreInventoryIfNeeded(Map<String, Object> sale) {
        if (number(sale.get("inventory_restocked")) == 1) {
            return;
        }
        boolean returnFlow = "RETURN".equals(String.valueOf(sale.get("type")));
        int previousStatus = number(sale.get("previous_order_status"));
        boolean unshippedRefund = !returnFlow
                && previousStatus == OrderStatusEnum.PAID.getIndex();
        if (returnFlow) {
            if (number(sale.get("status")) != SALE_RETURN_RECEIVED) {
                return;
            }
        } else if (!unshippedRefund) {
            return;
        }
        restoreInventory(sale);
    }

    private void restoreInventory(Map<String, Object> sale) {
        List<Map<String, Object>> items = jdbc.queryForList("""
                SELECT id, product_id, sku_id, quantity
                FROM after_sale_item WHERE after_sale_id=? AND inventory_restocked=0
                """, sale.get("id"));
        if (items.isEmpty()) {
            jdbc.update("UPDATE after_sale SET inventory_restocked=1 WHERE id=?", sale.get("id"));
            return;
        }
        boolean allRestored = true;
        for (Map<String, Object> item : items) {
            String operationKey = "after-sale-return:" + sale.get("after_sale_no")
                    + ":" + item.get("sku_id");
            try {
                checkResult(productFeignService.rollbackStock(
                        ((Number) item.get("product_id")).longValue(),
                        ((Number) item.get("sku_id")).longValue(),
                        ((Number) item.get("quantity")).intValue(), operationKey));
                jdbc.update("UPDATE after_sale_item SET inventory_restocked=1 WHERE id=?",
                        item.get("id"));
                log.info("售后退货库存回补成功 orderNo={}, afterSaleNo={}, skuId={}",
                        sale.get("order_no"), sale.get("after_sale_no"), item.get("sku_id"));
            } catch (Exception e) {
                allRestored = false;
                compensationService.record(String.valueOf(sale.get("order_no")),
                        "stock:" + operationKey, "STOCK_RESTORE",
                        ((Number) item.get("product_id")).longValue(),
                        ((Number) item.get("sku_id")).longValue(),
                        ((Number) item.get("quantity")).intValue(),
                        operationKey, null, e.getMessage());
                log.error("售后退货库存回补失败，已进入补偿 orderNo={}, afterSaleNo={}",
                        sale.get("order_no"), sale.get("after_sale_no"), e);
            }
        }
        if (allRestored) {
            jdbc.update("UPDATE after_sale SET inventory_restocked=1 WHERE id=?", sale.get("id"));
        }
    }

    private void restoreFullRefundBenefits(Map<String, Object> order) {
        String orderNo = String.valueOf(order.get("order_no"));
        if (order.get("coupon_record_id") != null) {
            try {
                checkResult(couponFeignService.restore(orderNo));
            } catch (Exception e) {
                compensationService.record(orderNo, "coupon-restore:" + orderNo,
                        "COUPON_RESTORE", null, null, null, orderNo, null, e.getMessage());
            }
        }
        int pointsUsed = order.get("points_used") == null ? 0 : number(order.get("points_used"));
        Long userId = ((Number) order.get("user_id")).longValue();
        String pointsRef = "order-full-refund:" + orderNo;
        if (pointsUsed > 0) {
            try {
                checkResult(userFeignService.changePoints(new PointsChangeDto(
                        userId, pointsUsed, "ORDER_REFUND", pointsRef, "全额退款返还抵扣积分")));
            } catch (Exception e) {
                compensationService.record(orderNo, "points-refund:" + orderNo,
                        "POINTS_REFUND", null, null, null, pointsRef, null, e.getMessage());
            }
        }
        int awarded = decimal(order.get("pay_amount")).setScale(0, RoundingMode.DOWN).intValue();
        if (awarded > 0) {
            try {
                checkResult(userFeignService.changePoints(new PointsChangeDto(
                        userId, awarded, "ORDER_REVERSE_AWARD", orderNo,
                        "全额退款冲正下单奖励")));
            } catch (Exception e) {
                compensationService.record(orderNo, "points-reverse:" + orderNo,
                        "POINTS_REVERSE_AWARD", null, null, null, orderNo, null, e.getMessage());
            }
        }
    }

    private Map<String, Object> order(String orderNo) {
        return one("SELECT * FROM orders WHERE order_no=?", orderNo);
    }

    private Map<String, Object> ownOrder(String orderNo, Long userId) {
        return one("SELECT * FROM orders WHERE order_no=? AND user_id=?", orderNo, userId);
    }

    private Map<String, Object> one(String sql, Object... args) {
        List<Map<String, Object>> rows = jdbc.queryForList(sql, args);
        if (rows.isEmpty()) {
            throw new BizException(BizCodeEnum.ORDER_NOT_EXIST);
        }
        return rows.get(0);
    }

    private Map<String, Object> oneForUpdate(String sql, Object... args) {
        List<Map<String, Object>> rows = jdbc.queryForList(sql + " FOR UPDATE", args);
        if (rows.isEmpty()) {
            throw new BizException(BizCodeEnum.ORDER_NOT_EXIST);
        }
        return rows.get(0);
    }

    private void transition(OrderStatusEnum from, OrderStatusEnum to, int actual) {
        if (actual != from.getIndex()) {
            throw new BizException(409, "订单当前状态为 " + statusName(actual) + "，不能执行该操作");
        }
        OrderStateMachine.requireTransition(from, to);
    }

    private void requireChanged(int changed, String message) {
        if (changed != 1) {
            throw new BizException(409, message);
        }
    }

    private void checkResult(JsonData result) {
        if (result == null) {
            throw new IllegalStateException("远程服务返回为空");
        }
        if (result.getCode() != Constants.BUSINESS_CODE_OK) {
            throw new IllegalStateException(result.getMsg());
        }
    }

    private Map<String, Object> toMap(JsonData data) {
        if (data == null || data.getData() == null) {
            throw new IllegalStateException("远程服务返回数据为空");
        }
        return com.alibaba.fastjson2.JSON.parseObject(
                com.alibaba.fastjson2.JSON.toJSONString(data.getData()), Map.class);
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
        for (OrderStatusEnum value : OrderStatusEnum.values()) {
            if (value.getIndex() == status) {
                return value.getName();
            }
        }
        return "未知";
    }

    private int number(Object value) {
        return value instanceof Number number ? number.intValue()
                : Integer.parseInt(String.valueOf(value));
    }

    private BigDecimal decimal(Object value) {
        return value == null ? BigDecimal.ZERO
                : new BigDecimal(String.valueOf(value)).setScale(2, RoundingMode.HALF_UP);
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private String trimToNull(String value) {
        return blank(value) ? null : value.trim();
    }

    private String toJson(List<String> values) {
        if (values == null || values.isEmpty()) {
            return "[]";
        }
        return com.alibaba.fastjson2.JSON.toJSONString(values.stream()
                .filter(value -> value != null && !value.isBlank()).limit(6).toList());
    }

    private record SaleItem(Long orderItemId, Long productId, Long skuId, int quantity) {
    }
}
