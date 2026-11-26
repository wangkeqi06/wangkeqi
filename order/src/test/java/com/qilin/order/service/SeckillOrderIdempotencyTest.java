package com.qilin.order.service;

import com.qilin.order.dto.SeckillOrderDto;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SeckillOrderIdempotencyTest {

    @Test
    void requestIdCreatesStableAndDistinctTradeNumbers() {
        SeckillOrderDto first = request("request-a");
        SeckillOrderDto same = request("request-a");
        SeckillOrderDto second = request("request-b");

        String firstTradeNo = SeckillOrderService.tradeNo(first);
        assertEquals(firstTradeNo, SeckillOrderService.tradeNo(same));
        assertNotEquals(firstTradeNo, SeckillOrderService.tradeNo(second));
        assertTrue(firstTradeNo.length() <= 64);
    }

    private SeckillOrderDto request(String requestId) {
        SeckillOrderDto dto = new SeckillOrderDto();
        dto.setActivityId(42L);
        dto.setRequestId(requestId);
        return dto;
    }
}
