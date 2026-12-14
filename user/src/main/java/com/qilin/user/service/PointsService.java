package com.qilin.user.service;

import com.qilin.common.exception.BizException;
import com.qilin.user.dto.PointsChangeRequest;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class PointsService {

    public static final int POINTS_PER_YUAN = 100;
    /**
     * 积分余额上限。用 int 直接相加会溢出成负数（2147483647 + 1 = -2147483648），
     * 而负余额等于白送抵扣额度，所以统一用 long 计算后再收紧到这个上限。
     */
    private static final int MAX_BALANCE = 100_000_000;
    private static final Set<String> CREDIT_TYPES = Set.of("ORDER_REFUND", "ORDER_AWARD");
    private static final Set<String> DEBIT_TYPES = Set.of("ORDER_USE", "ORDER_REVERSE_AWARD");

    private final JdbcTemplate jdbc;

    public PointsService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Map<String, Object> wallet(Long userId) {
        Integer balance = jdbc.queryForObject(
                "SELECT points FROM `user` WHERE id=?", Integer.class, userId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("balance", balance == null ? 0 : balance);
        result.put("pointsPerYuan", POINTS_PER_YUAN);
        result.put("ledger", jdbc.queryForList("""
                SELECT change_amount AS changeAmount, balance_after AS balanceAfter,
                       type, reference_no AS referenceNo, description, create_time AS createTime
                FROM user_points_ledger WHERE user_id=?
                ORDER BY create_time DESC, id DESC LIMIT 100
                """, userId));
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> change(PointsChangeRequest request) {
        validate(request);
        String type = request.getType().toUpperCase();
        if (!CREDIT_TYPES.contains(type) && !DEBIT_TYPES.contains(type)) {
            throw new BizException(400, "不支持的积分流水类型");
        }
        List<Map<String, Object>> existing = jdbc.queryForList("""
                SELECT change_amount, balance_after
                FROM user_points_ledger
                WHERE user_id=? AND type=? AND reference_no=?
                """, request.getUserId(), type, request.getReferenceNo());
        if (!existing.isEmpty()) {
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("balance", existing.get(0).get("balance_after"));
            result.put("change", existing.get(0).get("change_amount"));
            result.put("idempotent", true);
            return result;
        }

        Integer current;
        try {
            current = jdbc.queryForObject(
                    "SELECT points FROM `user` WHERE id=? FOR UPDATE",
                    Integer.class, request.getUserId());
        } catch (EmptyResultDataAccessException e) {
            // queryForObject 查不到会直接抛异常，原来那个 `current == null` 分支永远走不到，
            // 结果"用户不存在"变成了 500 系统繁忙。
            throw new BizException(404, "用户不存在");
        }
        if (current == null) {
            throw new BizException(404, "用户不存在");
        }
        int requested = request.getPoints();
        int change = CREDIT_TYPES.contains(type) ? requested : -requested;
        long computed = (long) current + change;
        if (computed > MAX_BALANCE) {
            throw new BizException(400, "积分余额超出上限");
        }
        if (computed < 0) {
            if ("ORDER_USE".equals(type)) {
                throw new BizException(409, "可用积分不足");
            }
            // 冲正奖励时用户可能已经把积分花掉了：最多扣到 0，不产生负余额负债。
            change = -current;
            computed = 0;
        }
        int after = (int) computed;
        jdbc.update("UPDATE `user` SET points=?, update_time=NOW() WHERE id=?",
                after, request.getUserId());
        jdbc.update("""
                INSERT INTO user_points_ledger
                  (user_id, change_amount, balance_after, type, reference_no, description)
                VALUES (?, ?, ?, ?, ?, ?)
                """, request.getUserId(), change, after, type,
                request.getReferenceNo(), request.getDescription());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("balance", after);
        result.put("change", change);
        result.put("idempotent", false);
        return result;
    }

    private void validate(PointsChangeRequest request) {
        if (request == null || request.getUserId() == null || request.getPoints() == null
                || request.getPoints() <= 0 || request.getType() == null
                || request.getType().isBlank() || request.getReferenceNo() == null
                || request.getReferenceNo().isBlank() || request.getReferenceNo().length() > 64) {
            throw new BizException(400, "积分流水参数不完整");
        }
    }
}
