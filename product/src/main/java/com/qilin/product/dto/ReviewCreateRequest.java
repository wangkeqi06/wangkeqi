package com.qilin.product.dto;

import lombok.Data;

import java.util.List;

@Data
public class ReviewCreateRequest {
    private Long productId;
    private String orderNo;
    private Integer rating;
    private String content;
    private List<String> images;
}
