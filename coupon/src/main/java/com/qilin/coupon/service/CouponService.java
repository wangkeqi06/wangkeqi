package com.qilin.coupon.service;

import com.qilin.common.exception.BizException;
import com.qilin.coupon.dto.CouponCreateRequest;
import com.qilin.coupon.dto.CouponOrderRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@Service
public class CouponService {

    /** 券类型 */
    private static final String TYPE_FULL_REDUCTION = "FULL_REDUCTION";
    private static final String TYPE_DISCOUNT = "DISCOUNT";

    /** 适用范围 */
    private static final String SCOPE_ALL = "ALL";
    private static final String SCOPE_PRODUCT = "PRODUCT";
    private static final String SCOPE_CATEGORY = "CATEGORY";

    /** 券状态 */
    private static final int STATUS_UNUSED = 0;
    private static final int STATUS_LOCKED = 1;
    private static final int STATUS_USED = 2;

    private static final String NOT_APPLICABLE = "优惠券不适用于当前商品";
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final JdbcTemplate jdbc;

    public CouponService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Map<String, Object>> center() {
        return jdbc.queryForList("""
                SELECT id, name, type, threshold_amount AS thresholdAmount,
                       discount_amount AS discountAmount, discount_rate AS discountRate,
                       scope_type AS scopeType, category_id AS categoryId, product_ids AS productIds,
                       start_time AS startTime, end_time AS endTime,
                       (total_quantity-claimed_quantity) AS remaining,
                       per_user_limit AS perUserLimit
                FROM coupon_template
                WHERE status=1 AND start_time<=NOW() AND end_time>NOW()
                  AND claimed_quantity<total_quantity
                ORDER BY end_time, id
                """);
    }

    public List<Map<String, Object>> allTemplates() {
        return jdbc.queryForList("""
                SELECT id, name, type, threshold_amount AS thresholdAmount,
                       discount_amount AS discountAmount, discount_rate AS discountRate,
                       scope_type AS scopeType, category_id AS categoryId, product_ids AS productIds,
                       start_time AS startTime, end_time AS endTime,
                       total_quantity AS totalQuantity, claimed_quantity AS claimedQuantity,
                       per_user_limit AS perUserLimit, status, create_time AS createTime
                FROM coupon_template
                ORDER BY id DESC LIMIT 200
                """);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long claim(Long couponId, Long userId) {
        Map<String, Object> coupon = oneForUpdate(
                "SELECT * FROM coupon_template WHERE id=? AND status=1 FOR UPDATE", couponId);
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime start = localDateTime(coupon.get("start_time"));
        LocalDateTime end = localDateTime(coupon.get("end_time"));
        require(!now.isBefore(start) && now.isBefore(end), "优惠券不在领取时间");
        int total = number(coupon.get("total_quantity"));
        int claimed = number(coupon.get("claimed_quantity"));
        require(claimed < total, "优惠券已领完");
        int limit = number(coupon.get("per_user_limit"));
        Integer mine = jdbc.queryForObject(
                "SELECT COUNT(*) FROM coupon_user WHERE coupon_id=? AND user_id=?",
                Integer.class, couponId, userId);
        require(mine != null && mine < limit, "已达到每人限领数量");
        int updated = jdbc.update(
                "UPDATE coupon_template SET claimed_quantity=claimed_quantity+1 "
                        + "WHERE id=? AND status=1 AND claimed_quantity<total_quantity",
                couponId);
        require(updated == 1, "优惠券已领完，请稍后再试");
        jdbc.update("""
                INSERT INTO coupon_user(coupon_id, user_id, status, expire_time)
                VALUES (?, ?, 0, ?)
                """, couponId, userId, Timestamp.valueOf(end));
        return jdbc.queryForObject(
                "SELECT MAX(id) FROM coupon_user WHERE coupon_id=? AND user_id=?",
                Long.class, couponId, userId);
    }

    public List<Map<String, Object>> myCoupons(Long userId) {
        return jdbc.queryForList("""
                SELECT cu.id, cu.coupon_id AS couponId, cu.status, cu.order_no AS orderNo,
                       cu.expire_time AS expireTime, cu.create_time AS createTime,
                       ct.name, ct.type, ct.threshold_amount AS thresholdAmount,
                       ct.discount_amount AS discountAmount, ct.discount_rate AS discountRate,
                       ct.scope_type AS scopeType, ct.category_id AS categoryId,
                       ct.product_ids AS productIds
                FROM coupon_user cu JOIN coupon_template ct ON ct.id=cu.coupon_id
                WHERE cu.user_id=?
                ORDER BY cu.status, cu.expire_time, cu.id DESC
                """, userId);
    }

    public BigDecimal quote(CouponOrderRequest request, Long userId) {
        validateOrderRequest(request, userId);
        Map<String, Object> row = jdbc.queryForMap("""
                SELECT cu.id, cu.user_id, cu.status, cu.expire_time,
                       ct.type, ct.threshold_amount, ct.discount_amount, ct.discount_rate,
                       ct.scope_type, ct.category_id, ct.product_ids
                FROM coupon_user cu JOIN coupon_template ct ON ct.id=cu.coupon_id
                WHERE cu.id=?
                """, request.getCouponRecordId());
        assertOwnerAndUsable(row, userId);
        assertScope(row, request.getProductIds(), request.getCategoryIds());
        try {
            return CouponCalculator.discount(
                    String.valueOf(row.get("type")),
                    decimal(row.get("threshold_amount")),
                    decimal(row.get("discount_amount")),
                    decimal(row.get("discount_rate")),
                    request.getOrderAmount());
        } catch (IllegalArgumentException e) {
            throw new BizException(400, e.getMessage());
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> lock(CouponOrderRequest request, Long userId) {
        validateOrderRequest(request, userId);
        if (request.getOrderNo() == null || request.getOrderNo().isBlank()) {
            throw new BizException(400, "订单号不能为空");
        }
        Map<String, Object> old = operation("lock:" + request.getOrderNo());
        if (old != null) {
            return old;
        }
        BigDecimal discount = quote(request, userId);
        // Seata AT 既不支持多表 UPDATE（beforeImage 会把 join 展开成 SELECT ... FOR UPDATE，
        // 两张表都有 update_time 导致列名歧义），也不支持 IN 子查询。
        // 因此模板启用状态先单独查一次，再执行单表 UPDATE，判定结果与原 JOIN 条件等价。
        List<Integer> templateStatus = jdbc.queryForList(
                "SELECT ct.status FROM coupon_user cu JOIN coupon_template ct ON ct.id=cu.coupon_id WHERE cu.id=?",
                Integer.class, request.getCouponRecordId());
        boolean templateEnabled = !templateStatus.isEmpty() && number(templateStatus.get(0)) == 1;
        int updated = !templateEnabled ? 0 : jdbc.update("""
                UPDATE coupon_user
                SET status=1, order_no=?, lock_time=NOW()
                WHERE id=? AND user_id=? AND status=0 AND expire_time>NOW()
                """, request.getOrderNo(), request.getCouponRecordId(), userId);
        require(updated == 1, "优惠券已被使用或状态已变化");
        writeOperation("lock:" + request.getOrderNo(), "LOCK",
                request.getCouponRecordId(), request.getOrderNo(), discount.toPlainString());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("couponRecordId", request.getCouponRecordId());
        result.put("orderNo", request.getOrderNo());
        result.put("discountAmount", discount);
        result.put("status", "LOCKED");
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean use(String orderNo) {
        if (operation("use:" + orderNo) != null) {
            return true;
        }
        Map<String, Object> row = lockedCouponByOrder(orderNo);
        if (row == null) {
            return true;
        }
        int status = number(row.get("status"));
        if (status == STATUS_USED) {
            writeOperation("use:" + orderNo, "USE", recordId(row), orderNo, "ALREADY_USED");
            return true;
        }
        require(status == STATUS_LOCKED, "优惠券未锁定，不能核销");
        if (jdbc.update(
                "UPDATE coupon_user SET status=2, use_time=NOW() WHERE id=? AND status=1",
                row.get("id")) == 1) {
            writeOperation("use:" + orderNo, "USE", recordId(row), orderNo, "USED");
        }
        return true;
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean release(String orderNo) {
        if (operation("release:" + orderNo) != null) {
            return true;
        }
        Map<String, Object> row = lockedCouponByOrder(orderNo);
        if (row == null) {
            return true;
        }
        int status = number(row.get("status"));
        if (status == STATUS_USED) {
            log.warn("已核销优惠券不能退回 orderNo={}", orderNo);
            return false;
        }
        if (status == STATUS_UNUSED) {
            writeOperation("release:" + orderNo, "RELEASE", recordId(row), orderNo, "ALREADY_RELEASED");
            return true;
        }
        if (jdbc.update("""
                UPDATE coupon_user SET status=0, order_no=NULL, lock_time=NULL
                WHERE id=? AND status=1
                """, row.get("id")) == 1) {
            writeOperation("release:" + orderNo, "RELEASE", recordId(row), orderNo, "RELEASED");
        }
        return true;
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean restoreUsed(String orderNo) {
        String key = "restore:" + orderNo;
        if (operation(key) != null) {
            return true;
        }
        Map<String, Object> row = lockedCouponByOrder(orderNo);
        if (row == null) {
            return true;
        }
        int status = number(row.get("status"));
        if (status == STATUS_UNUSED) {
            writeOperation(key, "RESTORE", recordId(row), orderNo, "ALREADY_RESTORED");
            return true;
        }
        require(status == STATUS_USED, "优惠券当前状态不能返还");
        int updated = jdbc.update("""
                UPDATE coupon_user
                SET status=0, order_no=NULL, lock_time=NULL, use_time=NULL
                WHERE id=? AND status=2
                """, row.get("id"));
        require(updated == 1, "优惠券返还失败，请重试");
        writeOperation(key, "RESTORE", recordId(row), orderNo, "RESTORED");
        return true;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long create(CouponCreateRequest request, Long adminId) {
        validateTemplate(request);
        String products = request.getProductIds() == null ? null : request.getProductIds().stream()
                .map(String::valueOf).collect(Collectors.joining(","));
        jdbc.update("""
                INSERT INTO coupon_template
                (name, type, threshold_amount, discount_amount, discount_rate, scope_type,
                 category_id, product_ids, start_time, end_time, total_quantity,
                 claimed_quantity, per_user_limit, status, create_by)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?, 0, ?)
                """, request.getName().trim(), request.getType().toUpperCase(),
                request.getThresholdAmount(), request.getDiscountAmount(), request.getDiscountRate(),
                request.getScopeType().toUpperCase(), request.getCategoryId(), products,
                Timestamp.valueOf(request.getStartTime()), Timestamp.valueOf(request.getEndTime()),
                request.getTotalQuantity(), request.getPerUserLimit(), adminId);
        return jdbc.queryForObject(
                "SELECT MAX(id) FROM coupon_template WHERE create_by=?", Long.class, adminId);
    }

    public boolean publish(Long couponId, boolean enabled) {
        return jdbc.update("UPDATE coupon_template SET status=? WHERE id=?",
                enabled ? 1 : 0, couponId) > 0;
    }

    private Map<String, Object> oneForUpdate(String sql, Object... args) {
        List<Map<String, Object>> rows = jdbc.queryForList(sql, args);
        if (rows.isEmpty()) {
            throw new BizException(404, "优惠券不存在");
        }
        return rows.get(0);
    }

    /**
     * 按订单号取券记录并加行锁；没有记录返回 null。
     * use / release / restoreUsed 三个状态流转共用同一段加锁查询。
     */
    private Map<String, Object> lockedCouponByOrder(String orderNo) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, status FROM coupon_user WHERE order_no=? FOR UPDATE", orderNo);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private Map<String, Object> operation(String key) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT result FROM coupon_operation WHERE operation_key=?", key);
        if (rows.isEmpty()) {
            return null;
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("status", "IDEMPOTENT");
        data.put("result", rows.get(0).get("result"));
        return data;
    }

    private void writeOperation(String key, String type, Long recordId, String orderNo, String result) {
        try {
            jdbc.update("""
                    INSERT INTO coupon_operation(operation_key, operation_type, coupon_record_id, order_no, result)
                    VALUES (?, ?, ?, ?, ?)
                    """, key, type, recordId, orderNo, result);
        } catch (DuplicateKeyException ignored) {
            // A duplicate request was already completed first.
        }
    }

    private void assertOwnerAndUsable(Map<String, Object> row, Long userId) {
        require(((Number) row.get("user_id")).longValue() == userId, "不能使用其他用户的优惠券");
        require(number(row.get("status")) == STATUS_UNUSED, "优惠券已使用或已锁定");
        require(LocalDateTime.now().isBefore(localDateTime(row.get("expire_time"))), "优惠券已过期");
    }

    private void assertScope(Map<String, Object> row, List<Long> productIds, List<Long> categoryIds) {
        String scope = String.valueOf(row.get("scope_type"));
        if (SCOPE_ALL.equalsIgnoreCase(scope)) {
            return;
        }
        if (SCOPE_CATEGORY.equalsIgnoreCase(scope)) {
            Object configuredCategory = row.get("category_id");
            require(configuredCategory != null && categoryIds != null
                            && categoryIds.stream().map(String::valueOf)
                            .anyMatch(String.valueOf(configuredCategory)::equals),
                    NOT_APPLICABLE);
            return;
        }
        require(SCOPE_PRODUCT.equalsIgnoreCase(scope), "优惠券适用范围配置错误");
        String configured = row.get("product_ids") == null ? "" : String.valueOf(row.get("product_ids"));
        if (configured.isBlank() || productIds == null || productIds.isEmpty()) {
            throw new BizException(400, NOT_APPLICABLE);
        }
        List<Long> allowed = Arrays.stream(configured.split(","))
                .filter(value -> !value.isBlank()).map(Long::valueOf).toList();
        require(productIds.stream().allMatch(allowed::contains), NOT_APPLICABLE);
    }

    private void validateOrderRequest(CouponOrderRequest request, Long userId) {
        if (request == null || request.getCouponRecordId() == null
                || request.getOrderAmount() == null
                || request.getOrderAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BizException(400, "优惠券参数不完整");
        }
        if (userId == null) {
            throw new BizException(401, "请先登录");
        }
    }

    private void validateTemplate(CouponCreateRequest request) {
        // 先校验范围再校验整体：保持 null request 时优先返回"适用范围不能为空"的原有行为
        validateScope(request);
        if (request.getName() == null || request.getName().isBlank()
                || request.getType() == null
                || request.getStartTime() == null || request.getEndTime() == null
                || !request.getEndTime().isAfter(request.getStartTime())
                || request.getTotalQuantity() == null || request.getTotalQuantity() <= 0
                || request.getPerUserLimit() == null || request.getPerUserLimit() <= 0
                || request.getPerUserLimit() > request.getTotalQuantity()) {
            throw new BizException(400, "优惠券配置不合法");
        }
        String type = request.getType().toUpperCase();
        if (!TYPE_FULL_REDUCTION.equals(type) && !TYPE_DISCOUNT.equals(type)) {
            throw new BizException(400, "优惠券类型不支持");
        }
        if (TYPE_FULL_REDUCTION.equals(type)
                && (request.getDiscountAmount() == null
                || request.getDiscountAmount().compareTo(BigDecimal.ZERO) <= 0)) {
            throw new BizException(400, "满减金额必须大于 0");
        }
        if (TYPE_DISCOUNT.equals(type)
                && (request.getDiscountRate() == null
                || request.getDiscountRate().compareTo(BigDecimal.ZERO) <= 0
                || request.getDiscountRate().compareTo(BigDecimal.valueOf(100)) >= 0)) {
            throw new BizException(400, "折扣率必须大于 0 且小于 100");
        }
    }

    private void validateScope(CouponCreateRequest request) {
        if (request == null || request.getScopeType() == null) {
            throw new BizException(400, "优惠券适用范围不能为空");
        }
        String scope = request.getScopeType().toUpperCase();
        if (!SCOPE_ALL.equals(scope) && !SCOPE_PRODUCT.equals(scope) && !SCOPE_CATEGORY.equals(scope)) {
            throw new BizException(400, "优惠券适用范围不支持");
        }
        if (SCOPE_CATEGORY.equals(scope) && request.getCategoryId() == null) {
            throw new BizException(400, "分类券必须选择分类");
        }
        if (SCOPE_PRODUCT.equals(scope)
                && (request.getProductIds() == null || request.getProductIds().isEmpty())) {
            throw new BizException(400, "商品券必须选择商品");
        }
    }

    private void require(boolean condition, String message) {
        if (!condition) {
            throw new BizException(409, message);
        }
    }

    /** 券记录主键：JDBC 取回的数字类型不固定，统一按 long 取值 */
    private Long recordId(Map<String, Object> row) {
        return ((Number) row.get("id")).longValue();
    }

    private LocalDateTime localDateTime(Object value) {
        if (value instanceof LocalDateTime dateTime) {
            return dateTime;
        }
        if (value instanceof Timestamp timestamp) {
            return timestamp.toLocalDateTime();
        }
        if (value instanceof java.util.Date date) {
            return LocalDateTime.ofInstant(date.toInstant(), ZoneId.systemDefault());
        }
        if (value instanceof LocalDate date) {
            return date.atStartOfDay();
        }
        return LocalDateTime.parse(String.valueOf(value), DATE_TIME);
    }

    private int number(Object value) {
        return value instanceof Number number ? number.intValue() : Integer.parseInt(String.valueOf(value));
    }

    private BigDecimal decimal(Object value) {
        return value == null
                ? BigDecimal.ZERO
                : new BigDecimal(String.valueOf(value)).setScale(2, RoundingMode.HALF_UP);
    }
}