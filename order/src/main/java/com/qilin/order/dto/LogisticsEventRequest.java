package com.qilin.order.dto;

import lombok.Data;

@Data
public class LogisticsEventRequest {
    private String orderNo;
    private String description;
    private String location;
}
