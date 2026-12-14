package com.qilin.payment.controller;

import com.alipay.api.internal.util.AlipaySignature;
import com.qilin.common.constants.BizCodeEnum;
import com.qilin.common.exception.BizException;
import com.qilin.common.utils.JsonData;
import com.qilin.common.utils.LoginUserHolder;
import com.qilin.common.vo.LoginUser;
import com.qilin.payment.dto.CreatePaymentRequest;
import com.qilin.payment.entity.PaymentOrder;
import com.qilin.payment.service.PaymentService;
import com.qilin.payment.service.PaymentVerifier;
import com.qilin.payment.config.PaymentProperties;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.MediaType;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 基础模拟支付接口。
 */
@RestController
@RequestMapping("api/payment/v1")
public class PaymentController {

    private static final String CHANNEL_MOCK = "MOCK";
    private static final String CHANNEL_ALIPAY = "ALIPAY";
    private static final String TRADE_SUCCESS = "TRADE_SUCCESS";
    private static final String TRADE_FINISHED = "TRADE_FINISHED";

    private final PaymentService paymentService;
    private final PaymentProperties properties;
    private final String internalToken;

    public PaymentController(PaymentService paymentService,
                             PaymentProperties properties,
                             @Value("${qilin.internal.token}") String internalToken) {
        this.paymentService = paymentService;
        this.properties = properties;
        this.internalToken = internalToken;
    }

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
        boolean pending = isPending(order);
        data.put("payUrl", pending ? paymentService.buildPayUrl(order) : null);
        data.put("payHtml", pending ? paymentService.checkoutHtml(order) : null);
        data.put("mock", CHANNEL_MOCK.equals(order.getChannel()));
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

    @GetMapping(value = "/alipay/form/{payNo}", produces = MediaType.TEXT_HTML_VALUE)
    public String alipayForm(@PathVariable String payNo) {
        PaymentOrder order = requireOwnPayment(payNo);
        if (!CHANNEL_ALIPAY.equals(order.getChannel())) {
            throw new BizException(400, "该支付单不是支付宝渠道");
        }
        if (!isPending(order)) {
            throw new BizException(BizCodeEnum.PAY_STATUS_ERROR);
        }
        String html = paymentService.checkoutHtml(order);
        if (html == null || html.isBlank()) {
            throw new BizException(502, "支付宝未返回收银台页面");
        }
        return html;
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

    @PostMapping(value = "/alipay/notify", produces = MediaType.TEXT_PLAIN_VALUE)
    public String alipayNotify(@RequestParam Map<String, String> params) {
        try {
            if (!verifyAlipaySignature(params)) {
                return "failure";
            }
            if (!equalsConfigured(properties.getAlipayAppId(), params.get("app_id"))
                    || !equalsOptional(properties.getAlipaySellerId(), params.get("seller_id"))) {
                return "failure";
            }
            String tradeStatus = params.get("trade_status");
            if (!isTradeSuccessful(tradeStatus)) {
                return "success";
            }
            paymentService.confirmAlipay(params.get("out_trade_no"), params.get("trade_no"),
                    new BigDecimal(params.get("total_amount")));
            return "success";
        } catch (Exception e) {
            return "failure";
        }
    }

    @GetMapping("/alipay/return")
    public ResponseEntity<Void> alipayReturn(@RequestParam Map<String, String> params) {
        String target = "/orders?payment=failed";
        try {
            if (verifyAlipaySignature(params)
                    && equalsConfigured(properties.getAlipayAppId(), params.get("app_id"))
                    && equalsOptional(properties.getAlipaySellerId(), params.get("seller_id"))) {
                String payNo = params.get("out_trade_no");
                PaymentOrder order = paymentService.getByPayNo(payNo);
                if (order != null && CHANNEL_ALIPAY.equals(order.getChannel())
                        && PaymentVerifier.amountMatches(order.getAmount(), params.get("total_amount"))) {
                    if (isTradeSuccessful(params.get("trade_status"))) {
                        paymentService.confirmAlipay(order.getPayNo(), params.get("trade_no"),
                                new BigDecimal(params.get("total_amount")));
                    } else {
                        paymentService.queryRemote(order.getPayNo());
                    }
                    target = "/orders/"
                            + URLEncoder.encode(order.getOrderNo(), StandardCharsets.UTF_8);
                }
            }
        } catch (Exception ignored) {
            // The signed notification and reconciliation jobs remain the fallback.
        }
        return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(target)).build();
    }

    @PostMapping("/internal/query/{payNo}")
    public JsonData query(@RequestHeader("X-Internal-Token") String token,
                          @PathVariable String payNo) {
        verifyInternalToken(token);
        return JsonData.ok(paymentService.queryRemote(payNo));
    }

    @PostMapping("/internal/refund/{payNo}")
    public JsonData refund(@RequestHeader("X-Internal-Token") String token,
                           @PathVariable String payNo,
                           @RequestParam BigDecimal amount,
                           @RequestParam(required = false) String refundNo) {
        verifyInternalToken(token);
        return JsonData.ok(paymentService.refund(payNo, amount, refundNo));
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

    private boolean equalsConfigured(String expected, String actual) {
        return expected != null && !expected.isBlank() && expected.equals(actual);
    }

    private boolean equalsOptional(String expected, String actual) {
        return expected == null || expected.isBlank() || expected.equals(actual);
    }

    private boolean verifyAlipaySignature(Map<String, String> params) throws Exception {
        return properties.getAlipayPublicKey() != null
                && !properties.getAlipayPublicKey().isBlank()
                && AlipaySignature.rsaCheckV1(params, properties.getAlipayPublicKey(), "UTF-8", "RSA2");
    }

    /** 支付单是否待支付（status=0） */
    private boolean isPending(PaymentOrder order) {
        return order.getStatus() != null && order.getStatus() == 0;
    }

    /** 支付宝交易成功的两种终态 */
    private boolean isTradeSuccessful(String tradeStatus) {
        return TRADE_SUCCESS.equals(tradeStatus) || TRADE_FINISHED.equals(tradeStatus);
    }
}
