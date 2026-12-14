package com.qilin.order.controller;

import com.qilin.common.annotation.AdminOnly;
import com.qilin.common.constants.Constants;
import com.qilin.common.utils.JsonData;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 后台订单查询与基础统计。
 */
@RestController
@RequestMapping("api/order/v1")
public class OrderManagementController {

    private final JdbcTemplate jdbcTemplate;

    public OrderManagementController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @AdminOnly(roles = {Constants.UserRoleEnum.ADMIN, Constants.UserRoleEnum.OPERATOR})
    @GetMapping("/admin/page")
    public JsonData adminPage(@RequestParam(required = false) Integer status,
                              @RequestParam(required = false) String keyword,
                              @RequestParam(defaultValue = "1") Integer pageNum,
                              @RequestParam(defaultValue = "10") Integer pageSize) {
        int current = Math.max(1, pageNum);
        int size = Math.min(100, Math.max(1, pageSize));
        String where = " WHERE 1=1";
        List<Object> args = new ArrayList<>();
        if (status != null) {
            where += " AND o.status=?";
            args.add(status);
        }
        if (keyword != null && !keyword.isBlank()) {
            where += " AND (o.order_no LIKE ? OR o.receiver_name LIKE ?)";
            String like = "%" + keyword.trim() + "%";
            args.add(like);
            args.add(like);
        }

        Integer total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM orders o" + where, Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(size);
        pageArgs.add((current - 1) * size);
        List<Map<String, Object>> records = jdbcTemplate.queryForList("""
                SELECT o.id, o.order_no, o.user_id, o.user_name, o.receiver_name,
                       o.receiver_phone, o.receiver_address, o.pay_amount,
                       o.refunded_amount, o.status, o.pay_no, o.create_time, o.pay_time,
                       o.shipping_company, o.tracking_no, o.shipped_time
                FROM orders o
                """ + where + " ORDER BY o.create_time DESC LIMIT ? OFFSET ?", pageArgs.toArray());

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("records", records);
        data.put("total", total == null ? 0 : total);
        data.put("pageNum", current);
        data.put("pageSize", size);
        return JsonData.ok(data);
    }

    @AdminOnly(roles = {Constants.UserRoleEnum.ADMIN, Constants.UserRoleEnum.OPERATOR})
    @GetMapping("/admin/stats")
    public JsonData stats() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("totalOrders", count("SELECT COUNT(*) FROM orders"));
        data.put("paidOrders", count(
                "SELECT COUNT(*) FROM orders WHERE status IN (1,3,4,5,6,7,9)"));
        data.put("revenue", decimal(
                "SELECT COALESCE(SUM(pay_amount-refunded_amount),0) FROM orders "
                        + "WHERE status IN (1,3,4,5,6,7,9)"));
        // 原来写 DATE(create_time)=CURRENT_DATE：函数包住列，索引直接失效，统计一次就是全表扫描。
        // 改成左闭右开的范围条件，能走 create_time 索引。
        data.put("todayOrders", count(
                "SELECT COUNT(*) FROM orders WHERE create_time >= CURRENT_DATE "
                        + "AND create_time < CURRENT_DATE + INTERVAL 1 DAY"));
        return JsonData.ok(data);
    }

    private Integer count(String sql) {
        Integer value = jdbcTemplate.queryForObject(sql, Integer.class);
        return value == null ? 0 : value;
    }

    private BigDecimal decimal(String sql) {
        BigDecimal value = jdbcTemplate.queryForObject(sql, BigDecimal.class);
        return value == null ? BigDecimal.ZERO : value;
    }
}
