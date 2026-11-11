package com.qilin.seckill.dto;

import lombok.Data;

@Data
public class ReservationRequest {
    private String requestId;
    private Long addressId;
}
