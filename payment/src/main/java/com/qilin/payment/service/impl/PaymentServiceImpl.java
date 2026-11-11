package com.qilin.payment.service.impl;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson2.JSON;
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
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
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

    @Autowired
    private PaymentProperties properties;

    @Autowired
    private RestTemplate restTemplate;

    @Override
    public PaymentOrder create(CreatePaymentRequest request) {
        if (request == null || StrUtil.isBlank(request.getOrderNo())
                || request.getAmount() == null
                || request.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BizException(BizCodeEnum.PAY_AMOUNT_ERROR);
        }

        PaymentOrder existing = getOne(new LambdaQueryWrapper<PaymentOrder>()
                .eq(PaymentOrder::getOrderNo, request.getOrderNo())
                .eq(PaymentOrder::getStatus, 0)
                .orderByDesc(PaymentOrder::getId)
                .last("limit 1"), false);
        if (existing != null) {
            return existing;
        }

        PaymentOrder order = new PaymentOrder();
        order.setPayNo("PAY" + System.currentTimeMillis()
                + ThreadLocalRandom.current().nextInt(1000, 9999));
        order.setOrderNo(request.getOrderNo());
        order.setUserId(request.getUserId());
        order.setAmount(request.getAmount().setScale(2, RoundingMode.HALF_UP));
        order.setSubject(StrUtil.blankToDefault(request.getSubject(), "商城订单"));
        order.setChannel("MOCK");
        order.setStatus(0);
        order.setNotifyUrl(request.getNotifyUrl());
        order.setNotifyStatus(0);
        order.setNotifyCount(0);
        order.setCreateTime(new Date());
        order.setUpdateTime(new Date());
        save(order);
        return order;
    }

    @Override
    public String buildPayUrl(PaymentOrder order) {
        return properties.getCashierUrl() + "?payNo=" + order.getPayNo();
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
        PaymentOrder order = getByPayNo(payNo);
        if (order == null) {
            throw new BizException(BizCodeEnum.PAY_ORDER_NOT_EXIST);
        }
        if (order.getStatus() != null && order.getStatus() == 1) {
            notifyOrder(order);
            return order;
        }
        if (order.getStatus() == null || order.getStatus() != 0) {
            throw new BizException(BizCodeEnum.PAY_STATUS_ERROR);
        }

        boolean updated = update(new LambdaUpdateWrapper<PaymentOrder>()
                .eq(PaymentOrder::getId, order.getId())
                .eq(PaymentOrder::getStatus, 0)
                .set(PaymentOrder::getStatus, 1)
                .set(PaymentOrder::getPayTime, new Date())
                .set(PaymentOrder::getUpdateTime, new Date()));
        if (!updated) {
            throw new BizException(BizCodeEnum.PAY_STATUS_ERROR);
        }
        order.setStatus(1);
        order.setPayTime(new Date());
        notifyOrder(order);
        return order;
    }

    @Override
    public boolean close(String payNo) {
        PaymentOrder order = getByPayNo(payNo);
        if (order == null || order.getStatus() == null) {
            return false;
        }
        if (order.getStatus() == 2) {
            return true;
        }
        if (order.getStatus() != 0) {
            return false;
        }
        return update(new LambdaUpdateWrapper<PaymentOrder>()
                .eq(PaymentOrder::getId, order.getId())
                .eq(PaymentOrder::getStatus, 0)
                .set(PaymentOrder::getStatus, 2)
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
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            HttpEntity<Map<String, String>> entity =
                    new HttpEntity<>(buildNotifyParams(order), headers);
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
            }
            return ok;
        } catch (Exception e) {
            log.warn("回调订单服务失败 orderNo={}", order.getOrderNo(), e);
            return false;
        }
    }
}
