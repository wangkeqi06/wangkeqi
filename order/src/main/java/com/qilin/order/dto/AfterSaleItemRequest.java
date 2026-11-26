package com.qilin.order.dto;

import lombok.Data;

@Data
public class AfterSaleItemRequest {
    private Long orderItemId;
    private Integer quantity;
}
