package com.qilin.order.controller;

import com.qilin.common.annotation.AdminOnly;
import com.qilin.common.constants.Constants;
import com.qilin.common.utils.JsonData;
import com.qilin.common.utils.LoginUserHolder;
import com.qilin.order.dto.AfterSaleRequest;
import com.qilin.order.dto.LogisticsEventRequest;
import com.qilin.order.dto.ShipRequest;
import com.qilin.order.dto.SeckillOrderDto;
import com.qilin.order.service.OrderLifecycleService;
import com.qilin.order.service.SeckillOrderService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("api/order/v1")
public class OrderLifecycleController {

    private final OrderLifecycleService lifecycleService;
    private final SeckillOrderService seckillOrderService;

    public OrderLifecycleController(OrderLifecycleService lifecycleService,
                                    SeckillOrderService seckillOrderService) {
        this.lifecycleService = lifecycleService;
        this.seckillOrderService = seckillOrderService;
    }

    @GetMapping("/logistics/{orderNo}")
    public JsonData logistics(@PathVariable String orderNo) {
        return JsonData.ok(lifecycleService.logistics(orderNo, userId()));
    }

    @PutMapping("/confirm/{orderNo}")
    public JsonData confirm(@PathVariable String orderNo) {
        lifecycleService.confirmReceipt(orderNo, userId());
        return JsonData.ok();
    }

    @PostMapping("/after-sales")
    public JsonData applyAfterSale(@RequestBody AfterSaleRequest request) {
        return JsonData.ok(lifecycleService.applyAfterSale(request, userId()));
    }

    @GetMapping("/after-sales")
    public JsonData afterSales() {
        return JsonData.ok(lifecycleService.afterSales(userId()));
    }

    @PutMapping("/after-sales/{afterSaleNo}/return-shipping")
    public JsonData submitReturnShipping(@PathVariable String afterSaleNo,
                                         @RequestParam String company,
                                         @RequestParam String trackingNo) {
        lifecycleService.submitReturnShipping(afterSaleNo, company, trackingNo, userId());
        return JsonData.ok();
    }

    @GetMapping("/notifications")
    public JsonData notifications() {
        return JsonData.ok(lifecycleService.notifications(userId()));
    }

    @PutMapping("/notifications/{id}/read")
    public JsonData readNotification(@PathVariable Long id) {
        lifecycleService.markNotificationRead(id, userId());
        return JsonData.ok();
    }

    @AdminOnly(roles = {Constants.UserRoleEnum.ADMIN, Constants.UserRoleEnum.OPERATOR})
    @PutMapping("/admin/ship")
    public JsonData ship(@RequestBody ShipRequest request) {
        lifecycleService.ship(request, userId());
        return JsonData.ok();
    }

    @AdminOnly(roles = {Constants.UserRoleEnum.ADMIN, Constants.UserRoleEnum.OPERATOR})
    @PostMapping("/admin/logistics/events")
    public JsonData addLogisticsEvent(@RequestBody LogisticsEventRequest request) {
        lifecycleService.addLogisticsEvent(request, userId());
        return JsonData.ok();
    }

    @AdminOnly(roles = {Constants.UserRoleEnum.ADMIN, Constants.UserRoleEnum.OPERATOR})
    @GetMapping("/admin/after-sales")
    public JsonData allAfterSales() {
        return JsonData.ok(lifecycleService.allAfterSales());
    }

    @AdminOnly(roles = {Constants.UserRoleEnum.ADMIN, Constants.UserRoleEnum.OPERATOR})
    @PutMapping("/admin/after-sales/{afterSaleNo}/audit")
    public JsonData audit(@PathVariable String afterSaleNo,
                          @RequestParam boolean approved,
                          @RequestParam(required = false) String reason) {
        lifecycleService.auditAfterSale(afterSaleNo, approved, reason, userId());
        return JsonData.ok();
    }

    @AdminOnly(roles = {Constants.UserRoleEnum.ADMIN, Constants.UserRoleEnum.OPERATOR})
    @PutMapping("/admin/after-sales/{afterSaleNo}/return-received")
    public JsonData returnReceived(@PathVariable String afterSaleNo) {
        lifecycleService.returnReceived(afterSaleNo, userId());
        return JsonData.ok();
    }

    @AdminOnly(roles = {Constants.UserRoleEnum.ADMIN, Constants.UserRoleEnum.OPERATOR})
    @PutMapping("/admin/after-sales/{afterSaleNo}/refunded")
    public JsonData markRefunded(@PathVariable String afterSaleNo) {
        lifecycleService.markRefunded(afterSaleNo, userId());
        return JsonData.ok();
    }

    @GetMapping("/internal/review/eligibility")
    public JsonData reviewEligibility(@RequestHeader("X-User-Id") Long userId,
                                      @RequestParam String orderNo,
                                      @RequestParam Long productId) {
        lifecycleService.verifyReviewEligibility(orderNo, productId, userId);
        return JsonData.ok(true);
    }

    @PostMapping("/internal/seckill/create")
    public JsonData createSeckillOrder(@RequestBody SeckillOrderDto request) {
        return JsonData.ok(seckillOrderService.create(request));
    }

    private Long userId() {
        return LoginUserHolder.get().getId();
    }
}
