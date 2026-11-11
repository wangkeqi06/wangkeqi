package com.qilin.order.controller;

import com.qilin.common.utils.JsonData;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("api/order/v1/internal/ai")
public class AiOrderQueryController {

    private final JdbcTemplate jdbc;

    public AiOrderQueryController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/orders")
    public JsonData orders(@RequestParam Long userId,
                           @RequestParam(required = false) Integer status,
                           @RequestParam(defaultValue = "10") Integer limit) {
        int size = Math.min(20, Math.max(1, limit));
        String sql = """
                SELECT order_no AS orderNo, status, pay_amount AS payAmount,
                       create_time AS createTime, shipping_company AS shippingCompany,
                       tracking_no AS trackingNo
                FROM orders WHERE user_id=?
                """ + (status == null ? "" : " AND status=?") + " ORDER BY id DESC LIMIT ?";
        return JsonData.ok(status == null
                ? jdbc.queryForList(sql, userId, size)
                : jdbc.queryForList(sql, userId, status, size));
    }

    @GetMapping("/order")
    public JsonData order(@RequestParam Long userId, @RequestParam String orderNo) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT order_no AS orderNo, status, total_amount AS totalAmount,
                       discount_amount AS discountAmount, pay_amount AS payAmount,
                       create_time AS createTime, pay_time AS payTime,
                       shipping_company AS shippingCompany, tracking_no AS trackingNo
                FROM orders WHERE user_id=? AND order_no=?
                """, userId, orderNo);
        if (rows.isEmpty()) {
            return JsonData.error(404, "订单不存在");
        }
        Map<String, Object> result = new LinkedHashMap<>(rows.get(0));
        result.put("items", jdbc.queryForList("""
                SELECT product_id AS productId, sku_id AS skuId, product_name AS productName,
                       sku_specs AS skuSpecs, price, num, total_price AS totalPrice
                FROM order_item WHERE order_no=?
                """, orderNo));
        return JsonData.ok(result);
    }

    @GetMapping("/logistics")
    public JsonData logistics(@RequestParam Long userId, @RequestParam String orderNo) {
        List<Map<String, Object>> orders = jdbc.queryForList("""
                SELECT order_no AS orderNo, shipping_company AS shippingCompany,
                       tracking_no AS trackingNo, shipped_time AS shippedTime
                FROM orders WHERE user_id=? AND order_no=?
                """, userId, orderNo);
        if (orders.isEmpty()) {
            return JsonData.error(404, "订单不存在");
        }
        Map<String, Object> result = new LinkedHashMap<>(orders.get(0));
        result.put("events", jdbc.queryForList("""
                SELECT description, location, event_time AS eventTime
                FROM logistics_event WHERE order_no=? ORDER BY id DESC
                """, orderNo));
        return JsonData.ok(result);
    }

    @GetMapping("/notifications")
    public JsonData notifications(@RequestParam Long userId) {
        return JsonData.ok(jdbc.queryForList("""
                SELECT title, content, type, create_time AS createTime
                FROM user_notification WHERE user_id=? ORDER BY id DESC LIMIT 20
                """, userId));
    }
}
