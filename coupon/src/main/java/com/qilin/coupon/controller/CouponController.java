package com.qilin.coupon.controller;

import com.qilin.common.annotation.AdminOnly;
import com.qilin.common.utils.JsonData;
import com.qilin.common.utils.LoginUserHolder;
import com.qilin.coupon.dto.CouponCreateRequest;
import com.qilin.coupon.dto.CouponOrderRequest;
import com.qilin.coupon.service.CouponService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("api/coupon/v1")
public class CouponController {

    private final CouponService couponService;

    public CouponController(CouponService couponService) {
        this.couponService = couponService;
    }

    @GetMapping("/center")
    public JsonData center() {
        return JsonData.ok(couponService.center());
    }

    @GetMapping("/mine")
    public JsonData mine() {
        return JsonData.ok(couponService.myCoupons(userId()));
    }

    @PostMapping("/claim/{couponId}")
    public JsonData claim(@PathVariable Long couponId) {
        return JsonData.ok(couponService.claim(couponId, userId()));
    }

    @PostMapping("/preview")
    public JsonData preview(@RequestBody CouponOrderRequest request) {
        return JsonData.ok(couponService.quote(request, userId()));
    }

    @PostMapping("/internal/quote")
    public JsonData internalQuote(@RequestBody CouponOrderRequest request) {
        return JsonData.ok(couponService.quote(request, request.getUserId()));
    }

    @PostMapping("/internal/lock")
    public JsonData lock(@RequestBody CouponOrderRequest request) {
        return JsonData.ok(couponService.lock(request, request.getUserId()));
    }

    @PostMapping("/internal/use/{orderNo}")
    public JsonData use(@PathVariable String orderNo) {
        return JsonData.ok(couponService.use(orderNo));
    }

    @PostMapping("/internal/release/{orderNo}")
    public JsonData release(@PathVariable String orderNo) {
        return JsonData.ok(couponService.release(orderNo));
    }

    @PostMapping("/internal/restore/{orderNo}")
    public JsonData restore(@PathVariable String orderNo) {
        return JsonData.ok(couponService.restoreUsed(orderNo));
    }

    @GetMapping("/internal/ai/center")
    public JsonData aiCenter() {
        return JsonData.ok(couponService.center());
    }

    @GetMapping("/internal/ai/mine")
    public JsonData aiMine(@RequestParam Long userId) {
        return JsonData.ok(couponService.myCoupons(userId));
    }

    @AdminOnly
    @GetMapping("/admin/templates")
    public JsonData templates() {
        return JsonData.ok(couponService.allTemplates());
    }

    @AdminOnly
    @PostMapping("/admin/create")
    public JsonData create(@RequestBody CouponCreateRequest request) {
        return JsonData.ok(couponService.create(request, userId()));
    }

    @AdminOnly
    @PutMapping("/admin/{couponId}/publish")
    public JsonData publish(@PathVariable Long couponId,
                            @RequestParam(defaultValue = "true") boolean enabled) {
        return couponService.publish(couponId, enabled) ? JsonData.ok() : JsonData.error(404, "优惠券不存在");
    }

    private Long userId() {
        return LoginUserHolder.get().getId();
    }
}
