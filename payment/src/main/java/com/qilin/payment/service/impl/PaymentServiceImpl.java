package com.qilin.payment.service.impl;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson2.JSON;
import com.alipay.api.AlipayClient;
import com.alipay.api.DefaultAlipayClient;
import com.alipay.api.request.AlipayTradeCloseRequest;
import com.alipay.api.request.AlipayTradePagePayRequest;
import com.alipay.api.request.AlipayTradeQueryRequest;
import com.alipay.api.request.AlipayTradeRefundRequest;
import com.alipay.api.response.AlipayTradeQueryResponse;
import com.alipay.api.response.AlipayTradeRefundResponse;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.qilin.common.constants.BizCodeEnum;
import com.qilin.common.exception.BizException;
import com.qilin.common.utils.PaySignUtil;
import com.qilin.payment.config.PaymentProperties;
import com.qilin.payment.dao.PaymentOrderDao;
import com.qilin.payment.dto.CreatePaymentRequest;
import com.qilin.payment.entity.PaymentOrder;
import com.qilin.payment.service.PaymentService;
import com.qilin.payment.service.PaymentVerifier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 模拟支付：创建支付单、确认付款、回调订单服务。
 */
@Slf4j
@Service("paymentService")
public class PaymentServiceImpl extends ServiceImpl<PaymentOrderDao, PaymentOrder>
        implements PaymentService {

    private static final String CHANNEL_MOCK = "MOCK";
    private static final String CHANNEL_ALIPAY = "ALIPAY";
    /** 支付单状态：0 待支付、1 已支付、2 已关闭。 */
    private static final int STATUS_WAIT_PAY = 0;
    private static final int STATUS_PAID = 1;
    private static final int STATUS_CLOSED = 2;

    @Autowired
    private PaymentProperties properties;

    @Autowired
    private RestTemplate restTemplate;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Override
    public PaymentOrder create(CreatePaymentRequest request) {
        if (request == null || StrUtil.isBlank(request.getOrderNo())
                || request.getAmount() == null
                || request.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BizException(BizCodeEnum.PAY_AMOUNT_ERROR);
        }

        String requestedChannel = StrUtil.blankToDefault(request.getChannel(), properties.getChannel())
                .toUpperCase();
        if (!CHANNEL_MOCK.equals(requestedChannel) && !CHANNEL_ALIPAY.equals(requestedChannel)) {
            throw new BizException(400, "不支持的支付渠道");
        }
        if (CHANNEL_MOCK.equals(requestedChannel) && !properties.isMockEnabled()) {
            throw new BizException(403, "Mock 支付已在当前环境关闭");
        }
        if (CHANNEL_ALIPAY.equals(requestedChannel) && !alipayConfigured()) {
            throw new BizException(503, "支付宝沙箱尚未配置，请设置 ALIPAY_APP_ID、ALIPAY_PRIVATE_KEY 和 ALIPAY_PUBLIC_KEY");
        }

        PaymentOrder existing = getByOrderNo(request.getOrderNo());
        if (existing != null) {
            if (existing.getAmount().compareTo(request.getAmount()) != 0) {
                throw new BizException(BizCodeEnum.PAY_AMOUNT_ERROR);
            }
            Integer status = existing.getStatus();
            if (status != null && status == STATUS_PAID) {
                return existing;
            }
            if (status != null && status == STATUS_WAIT_PAY) {
                if (requestedChannel.equals(existing.getChannel())) {
                    return existing;
                }
                close(existing.getPayNo());
            }
        }

        PaymentOrder order = new PaymentOrder();
        order.setPayNo("PAY" + System.currentTimeMillis()
                + ThreadLocalRandom.current().nextInt(1000, 9999));
        order.setOrderNo(request.getOrderNo());
        order.setUserId(request.getUserId());
        order.setAmount(request.getAmount().setScale(2, RoundingMode.HALF_UP));
        order.setSubject(StrUtil.blankToDefault(request.getSubject(), "商城订单"));
        order.setChannel(requestedChannel);
        order.setStatus(STATUS_WAIT_PAY);
        order.setNotifyUrl(request.getNotifyUrl());
        order.setNotifyStatus(0);
        order.setNotifyCount(0);
        order.setRefundStatus(0);
        order.setReconcileCount(0);
        order.setCreateTime(new Date());
        order.setUpdateTime(new Date());
        save(order);
        return order;
    }

    @Override
    public String buildPayUrl(PaymentOrder order) {
        if (CHANNEL_ALIPAY.equals(order.getChannel())) {
            return null;
        }
        // 前端只有一个 Vue SPA，收银台路由是 /payment/:orderNo（没有独立的 pay.html）
        return properties.getCashierUrl() + "/payment/" + order.getOrderNo();
    }

    @Override
    public PaymentOrder getByPayNo(String payNo) {
        return getOne(new LambdaQueryWrapper<PaymentOrder>().eq(PaymentOrder::getPayNo, payNo), false);
    }

    @Override
    public PaymentOrder getByOrderNo(String orderNo) {
        return getOne(new LambdaQueryWrapper<PaymentOrder>()
                .eq(PaymentOrder::getOrderNo, orderNo)
                .orderByDesc(PaymentOrder::getId)
                .last("limit 1"), false);
    }

    @Override
    public PaymentOrder pay(String payNo) {
        PaymentOrder order = requirePayOrder(payNo);
        if (!CHANNEL_MOCK.equals(order.getChannel())) {
            throw new BizException(400, "真实支付渠道不能调用 Mock 确认接口");
        }
        if (order.getStatus() != null && order.getStatus() == STATUS_PAID) {
            notifyOrder(order);
            return order;
        }
        if (order.getStatus() == null || order.getStatus() != STATUS_WAIT_PAY) {
            throw new BizException(BizCodeEnum.PAY_STATUS_ERROR);
        }

        boolean updated = update(new LambdaUpdateWrapper<PaymentOrder>()
                .eq(PaymentOrder::getId, order.getId())
                .eq(PaymentOrder::getStatus, STATUS_WAIT_PAY)
                .set(PaymentOrder::getStatus, STATUS_PAID)
                .set(PaymentOrder::getPayTime, new Date())
                .set(PaymentOrder::getUpdateTime, new Date()));
        if (!updated) {
            throw new BizException(BizCodeEnum.PAY_STATUS_ERROR);
        }
        return markPaidLocally(order);
    }

    @Override
    public boolean close(String payNo) {
        PaymentOrder order = getByPayNo(payNo);
        if (order == null || order.getStatus() == null) {
            return false;
        }
        if (order.getStatus() == STATUS_CLOSED) {
            return true;
        }
        if (order.getStatus() != STATUS_WAIT_PAY) {
            return false;
        }
        if (CHANNEL_ALIPAY.equals(order.getChannel()) && alipayConfigured()) {
            try {
                AlipayTradeCloseRequest request = new AlipayTradeCloseRequest();
                request.setBizContent(JSON.toJSONString(Map.of("out_trade_no", order.getPayNo())));
                var response = alipayClient().execute(request);
                if (!response.isSuccess() && !"ACQ.TRADE_NOT_EXIST".equals(response.getSubCode())) {
                    throw new BizException(502, "支付宝关闭交易失败: " + response.getSubMsg());
                }
            } catch (BizException e) {
                throw e;
            } catch (Exception e) {
                throw new BizException(502, "支付宝关闭交易失败");
            }
        }
        return update(new LambdaUpdateWrapper<PaymentOrder>()
                .eq(PaymentOrder::getId, order.getId())
                .eq(PaymentOrder::getStatus, STATUS_WAIT_PAY)
                .set(PaymentOrder::getStatus, STATUS_CLOSED)
                .set(PaymentOrder::getUpdateTime, new Date()));
    }

    @Override
    public Map<String, String> buildNotifyParams(PaymentOrder order) {
        Map<String, String> params = new LinkedHashMap<>();
        params.put("payNo", order.getPayNo());
        params.put("orderNo", order.getOrderNo());
        params.put("amount", order.getAmount().toPlainString());
        params.put("status", String.valueOf(order.getStatus()));
        params.put("channel", order.getChannel());
        params.put("timestamp", String.valueOf(System.currentTimeMillis()));
        params.put("sign", PaySignUtil.sign(params, properties.getSecret()));
        return params;
    }

    @Override
    public boolean notifyOrder(PaymentOrder order) {
        if (StrUtil.isBlank(order.getNotifyUrl())) {
            return false;
        }
        if (order.getNotifyStatus() != null && order.getNotifyStatus() == 1) {
            return true;
        }
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            HttpEntity<Map<String, String>> entity = new HttpEntity<>(buildNotifyParams(order), headers);
            ResponseEntity<String> response =
                    restTemplate.postForEntity(order.getNotifyUrl(), entity, String.class);
            boolean ok = response.getStatusCode().is2xxSuccessful()
                    && response.getBody() != null
                    && JSON.parseObject(response.getBody()).getIntValue("code") == 200;
            if (ok) {
                update(new LambdaUpdateWrapper<PaymentOrder>()
                        .eq(PaymentOrder::getId, order.getId())
                        .set(PaymentOrder::getNotifyStatus, 1)
                        .set(PaymentOrder::getUpdateTime, new Date()));
            } else {
                incrementNotifyFailure(order);
            }
            return ok;
        } catch (Exception e) {
            log.warn("回调订单服务失败 orderNo={}", order.getOrderNo(), e);
            return false;
        }
    }

    @Override
    public String checkoutHtml(PaymentOrder order) {
        if (order == null || !CHANNEL_ALIPAY.equals(order.getChannel())) {
            return null;
        }
        if (!alipayConfigured()) {
            throw new BizException(503, "支付宝沙箱尚未配置");
        }
        try {
            AlipayTradePagePayRequest request = new AlipayTradePagePayRequest();
            if (StrUtil.isNotBlank(properties.getAlipayNotifyUrl())) {
                request.setNotifyUrl(properties.getAlipayNotifyUrl());
            }
            if (StrUtil.isNotBlank(properties.getAlipayReturnUrl())) {
                request.setReturnUrl(properties.getAlipayReturnUrl());
            }
            Map<String, Object> biz = new LinkedHashMap<>();
            biz.put("out_trade_no", order.getPayNo());
            biz.put("total_amount", order.getAmount().toPlainString());
            biz.put("subject", order.getSubject());
            biz.put("product_code", "FAST_INSTANT_TRADE_PAY");
            request.setBizContent(JSON.toJSONString(biz));
            var response = alipayClient().pageExecute(request);
            if (!response.isSuccess() || StrUtil.isBlank(response.getBody())) {
                throw new BizException(502, "支付宝下单失败: "
                        + StrUtil.blankToDefault(response.getSubMsg(), response.getMsg()));
            }
            return response.getBody();
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            log.error("创建支付宝页面支付失败 payNo={}", order.getPayNo(), e);
            throw new BizException(502, "支付宝下单失败，请检查沙箱配置");
        }
    }

    @Override
    public PaymentOrder confirmAlipay(String payNo, String thirdTradeNo, BigDecimal paidAmount) {
        PaymentOrder order = getByPayNo(payNo);
        if (order == null || !CHANNEL_ALIPAY.equals(order.getChannel())) {
            throw new BizException(BizCodeEnum.PAY_ORDER_NOT_EXIST);
        }
        if (!PaymentVerifier.amountMatches(order.getAmount(),
                paidAmount == null ? null : paidAmount.toPlainString())) {
            throw new BizException(BizCodeEnum.PAY_AMOUNT_ERROR);
        }
        if (order.getStatus() != null && order.getStatus() == STATUS_PAID) {
            notifyOrder(order);
            return order;
        }
        if (order.getStatus() == null || (order.getStatus() != STATUS_WAIT_PAY
                && order.getStatus() != STATUS_CLOSED)) {
            throw new BizException(BizCodeEnum.PAY_STATUS_ERROR);
        }
        boolean updated = update(new LambdaUpdateWrapper<PaymentOrder>()
                .eq(PaymentOrder::getId, order.getId())
                .in(PaymentOrder::getStatus, STATUS_WAIT_PAY, STATUS_CLOSED)
                .set(PaymentOrder::getStatus, STATUS_PAID)
                .set(PaymentOrder::getThirdTradeNo, thirdTradeNo)
                .set(PaymentOrder::getPayTime, new Date())
                .set(PaymentOrder::getUpdateTime, new Date()));
        if (!updated) {
            PaymentOrder current = getByPayNo(payNo);
            if (current != null && current.getStatus() == STATUS_PAID) {
                notifyOrder(current);
                return current;
            }
            throw new BizException(BizCodeEnum.PAY_STATUS_ERROR);
        }
        order.setThirdTradeNo(thirdTradeNo);
        return markPaidLocally(order);
    }

    /** 本地对象同步为“已支付”，再回调订单服务；两处确认支付复用同一段逻辑。 */
    private PaymentOrder markPaidLocally(PaymentOrder order) {
        order.setStatus(STATUS_PAID);
        order.setPayTime(new Date());
        notifyOrder(order);
        return order;
    }

    @Override
    public Map<String, Object> queryRemote(String payNo) {
        PaymentOrder order = requirePayOrder(payNo);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("payNo", order.getPayNo());
        result.put("channel", order.getChannel());
        result.put("localStatus", order.getStatus());
        if (!CHANNEL_ALIPAY.equals(order.getChannel())) {
            result.put("remoteStatus", CHANNEL_MOCK);
            return result;
        }
        if (!alipayConfigured()) {
            throw new BizException(503, "支付宝沙箱尚未配置，无法主动查询");
        }
        try {
            AlipayTradeQueryRequest request = new AlipayTradeQueryRequest();
            request.setBizContent(JSON.toJSONString(Map.of("out_trade_no", order.getPayNo())));
            AlipayTradeQueryResponse response = alipayClient().execute(request);
            result.put("remoteStatus", response.getTradeStatus());
            result.put("thirdTradeNo", response.getTradeNo());
            if (response.isSuccess()
                    && ("TRADE_SUCCESS".equals(response.getTradeStatus())
                    || "TRADE_FINISHED".equals(response.getTradeStatus()))) {
                PaymentOrder confirmed = confirmAlipay(order.getPayNo(), response.getTradeNo(),
                        new BigDecimal(response.getTotalAmount()));
                // confirmAlipay 已经把状态写成已支付，这里必须同步内存对象，否则下面的更新会把它写回原值
                order.setStatus(confirmed.getStatus());
                order.setPayTime(confirmed.getPayTime());
                order.setThirdTradeNo(confirmed.getThirdTradeNo());
                result.put("localStatus", confirmed.getStatus());
            }
            // 只更新对账字段，避免整行覆盖把支付状态回滚
            order.setReconcileCount((order.getReconcileCount() == null ? 0 : order.getReconcileCount()) + 1);
            order.setLastReconcileTime(new Date());
            update(new LambdaUpdateWrapper<PaymentOrder>()
                    .eq(PaymentOrder::getId, order.getId())
                    .set(PaymentOrder::getReconcileCount, order.getReconcileCount())
                    .set(PaymentOrder::getLastReconcileTime, order.getLastReconcileTime()));
            recordReconcile(order, response.getTradeStatus(), response.getSubMsg());
            return result;
        } catch (Exception e) {
            recordReconcile(order, null, e.getMessage());
            throw new BizException(502, "支付宝主动查询失败");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> refund(String payNo, BigDecimal amount, String refundNo) {
        jdbcTemplate.queryForList("SELECT id FROM payment_order WHERE pay_no=? FOR UPDATE", payNo);
        PaymentOrder order = requirePayOrder(payNo);
        if (order.getStatus() == null || order.getStatus() != STATUS_PAID) {
            throw new BizException(BizCodeEnum.PAY_STATUS_ERROR);
        }
        BigDecimal refund = amount == null ? BigDecimal.ZERO : amount.setScale(2, RoundingMode.HALF_UP);
        if (!PaymentVerifier.cumulativeRefundAllowed(
                order.getAmount(), refundedBase(order), refund)) {
            throw new BizException(BizCodeEnum.PAY_AMOUNT_ERROR);
        }
        // 无退款单号且已全额退款：按幂等返回
        if (order.getRefundStatus() != null && order.getRefundStatus() == 1 && refundNo == null) {
            if (order.getRefundAmount() != null && order.getRefundAmount().compareTo(refund) == 0) {
                return refundResult(order, order.getRefundAmount(), true);
            }
            throw new BizException(409, "该支付单已退款");
        }

        String requestNo = StrUtil.blankToDefault(refundNo, "RF" + order.getPayNo() + System.currentTimeMillis());
        Map<String, Object> recordedRefund = findRefund(payNo, requestNo);
        if (recordedRefund != null) {
            if (decimal(recordedRefund.get("amount")).compareTo(refund) != 0) {
                throw new BizException(409, "同一退款单号对应的退款金额不一致");
            }
            return refundResult(order, cumulativeRefunded(payNo), true);
        }

        BigDecimal totalAfter = refundedBase(order).add(refund);
        if (totalAfter.compareTo(order.getAmount()) > 0) {
            throw new BizException(BizCodeEnum.PAY_AMOUNT_ERROR);
        }
        if (CHANNEL_ALIPAY.equals(order.getChannel())) {
            refundByAlipay(order, requestNo, refund);
        }

        jdbcTemplate.update("""
                INSERT INTO payment_refund(pay_no, refund_no, amount, status)
                VALUES (?, ?, ?, 1)
                """, payNo, requestNo, refund);
        boolean fullyRefunded = totalAfter.compareTo(order.getAmount()) == 0;
        order.setRefundStatus(fullyRefunded ? 1 : 2);
        order.setRefundNo(requestNo);
        order.setRefundAmount(totalAfter);
        order.setRefundTime(new Date());
        order.setRefundError(null);
        order.setUpdateTime(new Date());
        updateById(order);
        return refundResult(order, totalAfter, false);
    }

    private void refundByAlipay(PaymentOrder order, String requestNo, BigDecimal refund) {
        if (!alipayConfigured()) {
            throw new BizException(503, "支付宝沙箱尚未配置，无法退款");
        }
        try {
            AlipayTradeRefundRequest request = new AlipayTradeRefundRequest();
            Map<String, Object> biz = new LinkedHashMap<>();
            biz.put("out_trade_no", order.getPayNo());
            biz.put("refund_amount", refund.toPlainString());
            biz.put("out_request_no", requestNo);
            request.setBizContent(JSON.toJSONString(biz));
            AlipayTradeRefundResponse response = alipayClient().execute(request);
            if (!response.isSuccess()) {
                order.setRefundError(StrUtil.maxLength(response.getSubMsg(), 500));
                updateById(order);
                throw new BizException(502, "支付宝退款失败: "
                        + StrUtil.blankToDefault(response.getSubMsg(), response.getMsg()));
            }
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException(502, "支付宝退款失败");
        }
    }

    /** 退款基数：数据库累计退款与支付单上记录退款额的较大值（防止两者不一致时少算）。 */
    private BigDecimal refundedBase(PaymentOrder order) {
        BigDecimal recorded = order.getRefundAmount() == null ? BigDecimal.ZERO : order.getRefundAmount();
        return cumulativeRefunded(order.getPayNo()).max(recorded);
    }

    private Map<String, Object> findRefund(String payNo, String refundNo) {
        var rows = jdbcTemplate.queryForList(
                "SELECT amount FROM payment_refund WHERE pay_no=? AND refund_no=?", payNo, refundNo);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private BigDecimal cumulativeRefunded(String payNo) {
        BigDecimal value = jdbcTemplate.queryForObject("""
                SELECT COALESCE(SUM(amount), 0)
                FROM payment_refund WHERE pay_no=? AND status=1
                """, BigDecimal.class, payNo);
        return value == null ? BigDecimal.ZERO : value.setScale(2, RoundingMode.HALF_UP);
    }

    private Map<String, Object> refundResult(PaymentOrder order, BigDecimal totalRefunded,
                                             boolean idempotent) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("payNo", order.getPayNo());
        data.put("refundNo", order.getRefundNo());
        data.put("refundStatus", order.getRefundStatus());
        data.put("refundTime", order.getRefundTime());
        data.put("refundedAmount", totalRefunded);
        data.put("fullyRefunded", totalRefunded.compareTo(order.getAmount()) == 0);
        data.put("idempotent", idempotent);
        return data;
    }

    /** 取支付单，不存在直接抛业务异常（多处入口共用）。 */
    private PaymentOrder requirePayOrder(String payNo) {
        PaymentOrder order = getByPayNo(payNo);
        if (order == null) {
            throw new BizException(BizCodeEnum.PAY_ORDER_NOT_EXIST);
        }
        return order;
    }

    private BigDecimal decimal(Object value) {
        return value == null ? BigDecimal.ZERO
                : new BigDecimal(String.valueOf(value)).setScale(2, RoundingMode.HALF_UP);
    }

    private boolean alipayConfigured() {
        return !StrUtil.isBlank(properties.getAlipayAppId())
                && !StrUtil.isBlank(properties.getAlipayPrivateKey())
                && !StrUtil.isBlank(properties.getAlipayPublicKey())
                && !StrUtil.isBlank(properties.getAlipayGateway());
    }

    private AlipayClient alipayClient() {
        return new DefaultAlipayClient(
                properties.getAlipayGateway(),
                properties.getAlipayAppId(),
                properties.getAlipayPrivateKey(),
                "json",
                "UTF-8",
                properties.getAlipayPublicKey(),
                "RSA2");
    }

    private void incrementNotifyFailure(PaymentOrder order) {
        int count = order.getNotifyCount() == null ? 0 : order.getNotifyCount();
        update(new LambdaUpdateWrapper<PaymentOrder>()
                .eq(PaymentOrder::getId, order.getId())
                .set(PaymentOrder::getNotifyCount, count + 1)
                .set(PaymentOrder::getUpdateTime, new Date()));
    }

    private void recordReconcile(PaymentOrder order, String remoteStatus, String result) {
        try {
            jdbcTemplate.update("""
                    INSERT INTO payment_reconcile_log(pay_no, channel, local_status, remote_status, result)
                    VALUES (?, ?, ?, ?, ?)
                    """, order.getPayNo(), order.getChannel(), order.getStatus(),
                    StrUtil.maxLength(remoteStatus, 32), StrUtil.maxLength(result, 255));
        } catch (Exception e) {
            log.warn("支付对账日志写入失败 payNo={}", order.getPayNo());
        }
    }
}