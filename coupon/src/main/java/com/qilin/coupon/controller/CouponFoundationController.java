package com.qilin.coupon.controller;

import com.qilin.common.utils.JsonData;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("api/coupon/v1")
public class CouponFoundationController {

    @GetMapping("/service-info")
    public JsonData serviceInfo() {
        return JsonData.ok(Map.of("service", "qilin-coupon", "domain", "coupon"));
    }
}
