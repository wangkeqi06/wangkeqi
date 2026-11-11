package com.qilin.payment.controller;

import com.qilin.common.constants.BizCodeEnum;
import com.qilin.common.exception.BizException;
import com.qilin.common.utils.JsonData;
import com.qilin.common.utils.LoginUserHolder;
import com.qilin.common.vo.LoginUser;
import com.qilin.payment.dto.CreatePaymentRequest;
import com.qilin.payment.entity.PaymentOrder;
import com.qilin.payment.service.PaymentService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 基础模拟支付接口。
 */
@RestController
@RequestMapping("api/payment/v1")
public class PaymentController {

    @Autowired
    private PaymentService paymentService;

    @Value("${qilin.internal.token}")
    private String internalToken;

    @PostMapping("/internal/create")
    public JsonData create(@RequestHeader("X-Internal-Token") String token,
                           @RequestBody CreatePaymentRequest request) {
        verifyInternalToken(token);
        PaymentOrder order = paymentService.create(request);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("payNo", order.getPayNo());
        data.put("orderNo", order.getOrderNo());
        data.put("amount", order.getAmount());
        data.put("status", order.getStatus());
        data.put("channel", order.getChannel());
        data.put("payUrl", paymentService.buildPayUrl(order));
        return JsonData.ok(data);
    }

    @GetMapping("/{payNo}")
    public JsonData detail(@PathVariable String payNo) {
        PaymentOrder order = requireOwnPayment(payNo);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("payNo", order.getPayNo());
        data.put("orderNo", order.getOrderNo());
        data.put("amount", order.getAmount());
        data.put("subject", order.getSubject());
        data.put("channel", order.getChannel());
        data.put("status", order.getStatus());
        data.put("payTime", order.getPayTime());
        return JsonData.ok(data);
    }

    @GetMapping("/by-order/{orderNo}")
    public JsonData byOrder(@PathVariable String orderNo) {
        PaymentOrder order = paymentService.getByOrderNo(orderNo);
        if (order == null) {
            return JsonData.ok(null);
        }
        verifyOwner(order);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("payNo", order.getPayNo());
        data.put("status", order.getStatus());
        data.put("amount", order.getAmount());
        data.put("channel", order.getChannel());
        return JsonData.ok(data);
    }

    @PostMapping("/pay/{payNo}")
    public JsonData pay(@PathVariable String payNo) {
        PaymentOrder existing = requireOwnPayment(payNo);
        PaymentOrder order = paymentService.pay(existing.getPayNo());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("payNo", order.getPayNo());
        data.put("status", order.getStatus());
        data.put("payTime", order.getPayTime());
        return JsonData.ok(data);
    }

    @PostMapping("/internal/close/{payNo}")
    public JsonData close(@RequestHeader("X-Internal-Token") String token,
                          @PathVariable String payNo) {
        verifyInternalToken(token);
        return paymentService.close(payNo)
                ? JsonData.ok()
                : JsonData.error(BizCodeEnum.PAY_STATUS_ERROR);
    }

    private PaymentOrder requireOwnPayment(String payNo) {
        PaymentOrder order = paymentService.getByPayNo(payNo);
        if (order == null) {
            throw new BizException(BizCodeEnum.PAY_ORDER_NOT_EXIST);
        }
        verifyOwner(order);
        return order;
    }

    private void verifyOwner(PaymentOrder order) {
        LoginUser user = LoginUserHolder.get();
        if (user == null || user.getId() == null) {
            throw new BizException(BizCodeEnum.NOT_LOGIN);
        }
        if (!user.getId().equals(order.getUserId())) {
            throw new BizException(BizCodeEnum.NO_PERMISSION);
        }
    }

    private void verifyInternalToken(String token) {
        if (token == null || !token.equals(internalToken)) {
            throw new BizException(BizCodeEnum.NO_PERMISSION);
        }
    }
}
