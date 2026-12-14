package com.qilin.seckill.service;

import com.alibaba.fastjson2.JSON;
import com.qilin.common.exception.BizException;
import com.qilin.common.utils.JsonData;
import com.qilin.seckill.config.RabbitConfig;
import com.qilin.seckill.dto.ActivityCreateRequest;
import com.qilin.seckill.dto.ReservationRequest;
import com.qilin.seckill.feign.OrderFeignService;
import com.qilin.seckill.feign.ProductFeignService;
import com.qilin.seckill.messaging.SeckillOrderMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
public class SeckillService {

    private static final String STOCK_PREFIX = "qilinmall:seckill:stock:";
    private static final String USER_PREFIX = "qilinmall:seckill:users:";
    private static final String RESERVATION_PREFIX = "qilinmall:seckill:reservation:";

    /** 活动状态：0=待预热 1=预热完成 2=进行中 3=已结束 4=已下架 */
    private static final int STATUS_READY = 1;
    private static final int STATUS_RUNNING = 2;

    /** 预约单状态：0=排队中（SQL 里另有 1=已建单 / 2=失败 / 3=已关闭） */
    private static final int REQUEST_PENDING = 0;

    /** 库存 key 的最短保留时间（秒），避免活动刚开始就被 TTL 清掉 */
    private static final long MIN_STOCK_TTL_SECONDS = 3600L;
    /** 预约标记的多余保留时间（秒）：活动结束后再留一天 */
    private static final long TTL_MARGIN_SECONDS = 86_400L;

    static final String RESERVE_LUA = """
            local stock = redis.call('GET', KEYS[1])
            if not stock then return -3 end
            local current = tonumber(redis.call('GET', KEYS[2]) or '0')
            if current >= tonumber(ARGV[2]) then return -2 end
            if tonumber(stock) <= 0 then return -1 end
            redis.call('DECR', KEYS[1])
            redis.call('INCR', KEYS[2])
            redis.call('EXPIRE', KEYS[2], ARGV[1])
            return tonumber(stock) - 1
            """;
    private static final String RELEASE_LUA = """
            local released = redis.call('SETNX', KEYS[1], '1')
            if released == 0 then return 0 end
            redis.call('EXPIRE', KEYS[1], ARGV[1])
            if redis.call('EXISTS', KEYS[2]) == 1 then redis.call('INCR', KEYS[2]) end
            local current = tonumber(redis.call('GET', KEYS[3]) or '0')
            if current > 0 then redis.call('DECR', KEYS[3]) end
            return 1
            """;

    private final JdbcTemplate jdbc;
    private final StringRedisTemplate redis;
    private final RabbitTemplate rabbitTemplate;
    private final ProductFeignService productFeignService;
    private final OrderFeignService orderFeignService;

    public SeckillService(JdbcTemplate jdbc,
                          StringRedisTemplate redis,
                          RabbitTemplate rabbitTemplate,
                          ProductFeignService productFeignService,
                          OrderFeignService orderFeignService) {
        this.jdbc = jdbc;
        this.redis = redis;
        this.rabbitTemplate = rabbitTemplate;
        this.productFeignService = productFeignService;
        this.orderFeignService = orderFeignService;
    }

    public List<Map<String, Object>> activities() {
        return jdbc.queryForList("""
                SELECT id, title, product_id AS productId, sku_id AS skuId,
                       seckill_price AS seckillPrice, total_stock AS totalStock,
                       available_stock AS availableStock, per_user_limit AS perUserLimit,
                       start_time AS startTime, end_time AS endTime, status
                FROM seckill_activity
                WHERE status IN (1,2) AND end_time>NOW()
                ORDER BY start_time, id
                """);
    }

    public Map<String, Object> activity(Long id) {
        Map<String, Object> row = rawActivity(id);
        if (!isSellable(row)) {
            throw new BizException(404, "秒杀活动不存在");
        }
        return row;
    }

    public Long create(ActivityCreateRequest request, Long adminId) {
        validateActivity(request);
        JsonData product = productFeignService.detail(request.getProductId());
        if (product == null || product.getCode() != 200 || product.getData() == null) {
            throw new BizException(400, "秒杀商品不存在或未上架");
        }
        Map<String, Object> detail = JSON.parseObject(JSON.toJSONString(product.getData()), Map.class);
        List<Map<String, Object>> skus = detail.get("skus") instanceof List<?> list
                ? (List<Map<String, Object>>) (List<?>) list : List.of();
        boolean skuExists = skus.stream().anyMatch(sku -> String.valueOf(request.getSkuId())
                .equals(String.valueOf(sku.get("id"))));
        if (!skuExists) {
            throw new BizException(400, "秒杀 SKU 不存在");
        }
        jdbc.update("""
                INSERT INTO seckill_activity(title, product_id, sku_id, seckill_price,
                  total_stock, available_stock, per_user_limit, start_time, end_time, status, create_by)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?)
                """, request.getTitle().trim(), request.getProductId(), request.getSkuId(),
                request.getSeckillPrice().setScale(2, RoundingMode.HALF_UP),
                request.getTotalStock(), request.getTotalStock(), request.getPerUserLimit(),
                Timestamp.valueOf(request.getStartTime()), Timestamp.valueOf(request.getEndTime()), adminId);
        return jdbc.queryForObject(
                "SELECT MAX(id) FROM seckill_activity WHERE create_by=?", Long.class, adminId);
    }

    public void preheat(Long activityId) {
        Map<String, Object> activity = rawActivity(activityId);
        int status = number(activity.get("status"));
        if (status == STATUS_RUNNING) {
            // 原来这里是"先无条件写 Redis、再条件更新状态"：对进行中的活动点一次预热，
            // 已售出的库存会被 available_stock 覆盖回去，等于凭空多出卖不完的货。
            throw new BizException(409, "活动进行中，不能重复预热");
        }
        long ttl = stockTtlSeconds(activity.get("end_time"));
        if (status == STATUS_READY) {
            // 已经预热过：只续 TTL，绝不覆盖已有库存值（覆盖会把已售的加回来）
            redis.expire(STOCK_PREFIX + activityId, Duration.ofSeconds(ttl));
            return;
        }
        int stock = number(activity.get("available_stock"));
        redis.opsForValue().set(STOCK_PREFIX + activityId, String.valueOf(stock),
                Duration.ofSeconds(ttl));
        jdbc.update("UPDATE seckill_activity SET status=1 WHERE id=? AND status IN (0,4)", activityId);
    }

    public void offline(Long activityId) {
        jdbc.update("UPDATE seckill_activity SET status=4 WHERE id=?", activityId);
        redis.delete(STOCK_PREFIX + activityId);
    }

    public Map<String, Object> reserve(Long activityId, ReservationRequest request, Long userId) {
        if (request == null || request.getRequestId() == null || request.getRequestId().isBlank()
                || request.getRequestId().length() > 64 || request.getAddressId() == null) {
            throw new BizException(400, "秒杀请求参数不完整");
        }
        // 幂等：同一个 requestId 重放时直接返回已存在的结果
        Map<String, Object> existed = existingResult(request.getRequestId(), activityId, userId);
        if (existed != null) {
            return existed;
        }
        Map<String, Object> activity = rawActivity(activityId);
        LocalDateTime now = LocalDateTime.now();
        if (!isSellable(activity)) {
            throw new BizException(409, "秒杀活动尚未开始或已下架");
        }
        if (now.isBefore(localDateTime(activity.get("start_time")))) {
            throw new BizException(409, "秒杀活动尚未开始");
        }
        if (!now.isBefore(localDateTime(activity.get("end_time")))) {
            throw new BizException(409, "秒杀活动已结束");
        }

        String token = UUID.randomUUID().toString().replace("-", "");
        try {
            jdbc.update("""
                    INSERT INTO seckill_request(request_id, activity_id, user_id, reservation_token,
                      status, expire_time)
                    VALUES (?, ?, ?, ?, 0, DATE_ADD(NOW(), INTERVAL 10 MINUTE))
                    """, request.getRequestId(), activityId, userId, token);
        } catch (DuplicateKeyException e) {
            Map<String, Object> duplicate = existingResult(request.getRequestId(), activityId, userId);
            if (duplicate != null) {
                return duplicate;
            }
            throw new BizException(409, "您已参加过该秒杀活动");
        }

        ensurePreheated(activity);
        Long result = redis.execute(new DefaultRedisScript<>(RESERVE_LUA, Long.class),
                List.of(STOCK_PREFIX + activityId, userKey(activityId, userId)),
                String.valueOf(stockTtlSeconds(activity.get("end_time"))),
                String.valueOf(number(activity.get("per_user_limit"))));
        long remaining = result == null ? -3 : result;
        if (remaining < 0) {
            String message = stockFailureMessage(remaining);
            failRequest(request.getRequestId(), message);
            throw new BizException(409, message);
        }

        try {
            rabbitTemplate.convertAndSend(RabbitConfig.EXCHANGE, RabbitConfig.ORDER_ROUTING_KEY,
                    buildOrderMessage(request, activity, activityId, userId, token));
        } catch (Exception e) {
            release(activityId, userId, token);
            failRequest(request.getRequestId(), "消息投递失败");
            throw new BizException(503, "秒杀排队服务暂不可用，请稍后重试");
        }
        Map<String, Object> resultData = new LinkedHashMap<>();
        resultData.put("requestId", request.getRequestId());
        resultData.put("status", REQUEST_PENDING);
        resultData.put("remaining", remaining);
        resultData.put("message", "抢购成功，订单创建中");
        return resultData;
    }

    public Map<String, Object> requestStatus(String requestId, Long userId) {
        Map<String, Object> request = requestByRequestId(requestId);
        if (request == null) {
            throw new BizException(404, "秒杀请求不存在");
        }
        if (longValue(request, "user_id") != userId) {
            throw new BizException(403, "无权查看该秒杀请求");
        }
        return requestResult(request);
    }

    @RabbitListener(queues = RabbitConfig.ORDER_QUEUE)
    public void consumeOrder(SeckillOrderMessage message) {
        Map<String, Object> request = requestByRequestId(message.getRequestId());
        // 不存在、已建单或已失败/关闭的请求都不再处理
        if (request == null || number(request.get("status")) != REQUEST_PENDING) {
            return;
        }
        try {
            Map<String, Object> orderRequest = new LinkedHashMap<>();
            orderRequest.put("userId", message.getUserId());
            orderRequest.put("requestId", message.getRequestId());
            orderRequest.put("activityId", message.getActivityId());
            orderRequest.put("addressId", message.getAddressId());
            orderRequest.put("productId", message.getProductId());
            orderRequest.put("skuId", message.getSkuId());
            orderRequest.put("num", message.getNum());
            orderRequest.put("seckillPrice", message.getPrice());
            JsonData response = orderFeignService.create(orderRequest);
            if (response == null || response.getCode() != 200 || response.getData() == null) {
                throw new IllegalStateException(response == null ? "订单服务无响应" : response.getMsg());
            }
            Map<String, Object> order = JSON.parseObject(JSON.toJSONString(response.getData()), Map.class);
            String orderNo = String.valueOf(order.get("orderNo"));
            int updated = jdbc.update("""
                    UPDATE seckill_request SET status=1, order_no=? WHERE request_id=? AND status=0
                    """, orderNo, message.getRequestId());
            if (updated == 1) {
                jdbc.update("""
                        UPDATE seckill_activity SET available_stock=GREATEST(0, available_stock-1)
                        WHERE id=?
                        """, message.getActivityId());
            }
        } catch (Exception e) {
            log.error("秒杀订单异步创建失败 requestId={}", message.getRequestId(), e);
            release(message.getActivityId(), message.getUserId(), message.getReservationToken());
            failRequest(message.getRequestId(), e.getMessage());
        }
    }

    public boolean releaseByOrderNo(String orderNo) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM seckill_request WHERE order_no=? AND status=1", orderNo);
        if (rows.isEmpty()) {
            return true;
        }
        Map<String, Object> request = rows.get(0);
        int updated = jdbc.update("""
                UPDATE seckill_request SET status=3, error_message='订单取消释放秒杀库存'
                WHERE id=? AND status=1
                """, request.get("id"));
        if (updated == 1) {
            release(longValue(request, "activity_id"), longValue(request, "user_id"),
                    String.valueOf(request.get("reservation_token")));
            jdbc.update("""
                    UPDATE seckill_activity SET available_stock=LEAST(total_stock, available_stock+1)
                    WHERE id=?
                    """, request.get("activity_id"));
        }
        return true;
    }

    @Scheduled(fixedDelay = 60_000)
    public void advanceActivitiesAndReleaseTimeouts() {
        jdbc.update("UPDATE seckill_activity SET status=2 WHERE status=1 AND start_time<=NOW() AND end_time>NOW()");
        List<Long> ended = jdbc.queryForList(
                "SELECT id FROM seckill_activity WHERE status IN (1,2) AND end_time<=NOW()", Long.class);
        for (Long id : ended) {
            jdbc.update("UPDATE seckill_activity SET status=3 WHERE id=?", id);
            redis.delete(STOCK_PREFIX + id);
        }
        List<Map<String, Object>> timedOut = jdbc.queryForList("""
                SELECT * FROM seckill_request
                WHERE status=0 AND expire_time<=NOW() ORDER BY id LIMIT 100
                """);
        for (Map<String, Object> request : timedOut) {
            int updated = jdbc.update("""
                    UPDATE seckill_request SET status=3, error_message='秒杀订单创建超时'
                    WHERE id=? AND status=0
                    """, request.get("id"));
            if (updated == 1) {
                release(longValue(request, "activity_id"), longValue(request, "user_id"),
                        String.valueOf(request.get("reservation_token")));
            }
        }
    }

    private void release(Long activityId, Long userId, String reservationToken) {
        long ttl = 7 * 24 * 3600;
        redis.execute(new DefaultRedisScript<>(RELEASE_LUA, Long.class),
                List.of(RESERVATION_PREFIX + reservationToken,
                        STOCK_PREFIX + activityId, userKey(activityId, userId)),
                String.valueOf(ttl));
    }

    static String userKey(Long activityId, Long userId) {
        return USER_PREFIX + activityId + ":" + userId;
    }

    private void ensurePreheated(Map<String, Object> activity) {
        Long id = longValue(activity, "id");
        // 原来固定写死 Duration.ofDays(2)，比活动结束时间早很多：活动还在进行、
        // 库存 key 却过期了，下一个请求就会用 DB 的 available_stock 重新回填。
        // 必须和 preheat() 用同一个 TTL 口径（活动结束时间 + 余量）。
        long ttl = stockTtlSeconds(activity.get("end_time"));
        int dbStock = number(activity.get("available_stock"));
        // DB 的 available_stock 只在消费端建单成功后才 -1，从预约到建单之间最长有
        // 10 分钟窗口。直接拿它回填等于把"在途预约"再卖一遍，所以先扣掉在途数量。
        Integer pending = jdbc.queryForObject(
                "SELECT COUNT(*) FROM seckill_request WHERE activity_id=? AND status IN (0,1)",
                Integer.class, id);
        int inFlight = pending == null ? 0 : pending;
        int safeStock = Math.max(0, dbStock - inFlight);
        Boolean filled = redis.opsForValue().setIfAbsent(STOCK_PREFIX + id,
                String.valueOf(safeStock), Duration.ofSeconds(ttl));
        if (Boolean.TRUE.equals(filled)) {
            log.warn("秒杀库存 key 缺失，已回填 activityId={} dbStock={} inFlight={} safeStock={} ttl={}s",
                    id, dbStock, inFlight, safeStock, ttl);
        }
    }

    /**
     * 同一 requestId 已经存在时的统一出口：校验归属后返回历史结果，不存在返回 null。
     * reserve 的入口检查与 DuplicateKeyException 兜底共用。
     */
    private Map<String, Object> existingResult(String requestId, Long activityId, Long userId) {
        Map<String, Object> existing = requestByRequestId(requestId);
        if (existing == null) {
            return null;
        }
        requireOwnRequest(existing, activityId, userId);
        return requestResult(existing);
    }

    /** 库存 key 的 TTL：活动结束时间 + 余量，且不少于 1 小时 */
    private long stockTtlSeconds(Object endTime) {
        return Math.max(MIN_STOCK_TTL_SECONDS,
                Duration.between(LocalDateTime.now(), localDateTime(endTime)).toSeconds()
                        + TTL_MARGIN_SECONDS);
    }

    /** Lua 脚本返回负值时的失败文案 */
    private String stockFailureMessage(long code) {
        return switch ((int) code) {
            case -2 -> "已达到每人限购数量";
            case -1 -> "秒杀商品已抢完";
            default -> "秒杀库存尚未预热";
        };
    }

    private boolean isSellable(Map<String, Object> activity) {
        int status = number(activity.get("status"));
        return status == STATUS_READY || status == STATUS_RUNNING;
    }

    private SeckillOrderMessage buildOrderMessage(ReservationRequest request, Map<String, Object> activity,
                                                  Long activityId, Long userId, String token) {
        SeckillOrderMessage message = new SeckillOrderMessage();
        message.setRequestId(request.getRequestId());
        message.setReservationToken(token);
        message.setActivityId(activityId);
        message.setUserId(userId);
        message.setAddressId(request.getAddressId());
        message.setProductId(longValue(activity, "product_id"));
        message.setSkuId(longValue(activity, "sku_id"));
        message.setNum(1);
        message.setPrice((BigDecimal) activity.get("seckill_price"));
        return message;
    }

    private Map<String, Object> rawActivity(Long activityId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM seckill_activity WHERE id=?", activityId);
        if (rows.isEmpty()) {
            throw new BizException(404, "秒杀活动不存在");
        }
        return rows.get(0);
    }

    private Map<String, Object> requestByRequestId(String requestId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM seckill_request WHERE request_id=?", requestId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private void requireOwnRequest(Map<String, Object> request, Long activityId, Long userId) {
        if (longValue(request, "activity_id") != activityId
                || longValue(request, "user_id") != userId) {
            throw new BizException(403, "无权查看该秒杀请求");
        }
    }

    private Map<String, Object> requestResult(Map<String, Object> request) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("requestId", request.get("request_id"));
        result.put("status", request.get("status"));
        result.put("orderNo", request.get("order_no"));
        result.put("errorMessage", request.get("error_message"));
        return result;
    }

    private void failRequest(String requestId, String message) {
        jdbc.update("""
                UPDATE seckill_request SET status=2, error_message=?
                WHERE request_id=? AND status=0
                """, message == null ? "秒杀订单创建失败" : message, requestId);
    }

    private void validateActivity(ActivityCreateRequest request) {
        if (request == null || request.getTitle() == null || request.getTitle().isBlank()
                || request.getProductId() == null || request.getSkuId() == null
                || request.getSeckillPrice() == null
                || request.getSeckillPrice().compareTo(BigDecimal.ZERO) <= 0
                || request.getTotalStock() == null || request.getTotalStock() <= 0
                || request.getPerUserLimit() == null || request.getPerUserLimit() <= 0
                || request.getPerUserLimit() > request.getTotalStock()
                || request.getStartTime() == null || request.getEndTime() == null
                || !request.getEndTime().isAfter(request.getStartTime())) {
            throw new BizException(400, "秒杀活动配置不合法");
        }
    }

    /** JDBC 回来的数字类型不固定，统一取 long（原先每处都写一遍强转，集中到这里） */
    private long longValue(Map<String, Object> row, String key) {
        return ((Number) row.get(key)).longValue();
    }

    private int number(Object value) {
        return value instanceof Number number ? number.intValue() : Integer.parseInt(String.valueOf(value));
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
        return LocalDateTime.parse(String.valueOf(value).replace(' ', 'T'));
    }
}