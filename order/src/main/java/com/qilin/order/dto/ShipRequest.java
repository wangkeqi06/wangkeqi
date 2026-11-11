package com.qilin.order.dto;

import lombok.Data;

@Data
public class ShipRequest {
    private String orderNo;
    private String shippingCompany;
    private String trackingNo;
}
