package com.qilin.order.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
public class AfterSaleRequest {
    private String requestId;
    private String orderNo;
    private String type;
    private String reason;
    private String description;
    private List<String> images;
    private BigDecimal refundAmount;
    private String returnShippingCompany;
    private String returnTrackingNo;
    private List<AfterSaleItemRequest> items;
}
