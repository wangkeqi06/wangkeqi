package com.qilin.seckill.controller;

import com.qilin.common.annotation.AdminOnly;
import com.qilin.common.utils.JsonData;
import com.qilin.common.utils.LoginUserHolder;
import com.qilin.seckill.dto.ActivityCreateRequest;
import com.qilin.seckill.dto.ReservationRequest;
import com.qilin.seckill.service.SeckillService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("api/seckill/v1")
public class SeckillController {

    private final SeckillService seckillService;

    public SeckillController(SeckillService seckillService) {
        this.seckillService = seckillService;
    }

    @GetMapping("/activities")
    public JsonData activities() {
        return JsonData.ok(seckillService.activities());
    }

    @GetMapping("/activities/{id}")
    public JsonData activity(@PathVariable Long id) {
        return JsonData.ok(seckillService.activity(id));
    }

    @PostMapping("/activities/{id}/reserve")
    public JsonData reserve(@PathVariable Long id, @RequestBody ReservationRequest request) {
        return JsonData.ok(seckillService.reserve(id, request, userId()));
    }

    @GetMapping("/requests/{requestId}")
    public JsonData requestStatus(@PathVariable String requestId) {
        return JsonData.ok(seckillService.requestStatus(requestId, userId()));
    }

    @AdminOnly
    @PostMapping("/admin/activities")
    public JsonData create(@RequestBody ActivityCreateRequest request) {
        return JsonData.ok(seckillService.create(request, userId()));
    }

    @AdminOnly
    @PutMapping("/admin/activities/{id}/preheat")
    public JsonData preheat(@PathVariable Long id) {
        seckillService.preheat(id);
        return JsonData.ok();
    }

    @AdminOnly
    @PutMapping("/admin/activities/{id}/offline")
    public JsonData offline(@PathVariable Long id) {
        seckillService.offline(id);
        return JsonData.ok();
    }

    @PostMapping("/internal/orders/{orderNo}/release")
    public JsonData release(@PathVariable String orderNo) {
        return JsonData.ok(seckillService.releaseByOrderNo(orderNo));
    }

    private Long userId() {
        return LoginUserHolder.get().getId();
    }
}
