package com.qilin.seckill.controller;

import com.qilin.common.utils.JsonData;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("api/seckill/v1")
public class SeckillFoundationController {

    @GetMapping("/service-info")
    public JsonData serviceInfo() {
        return JsonData.ok(Map.of("service", "qilin-seckill", "domain", "seckill"));
    }
}
