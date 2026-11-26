package com.qilin.user.dto;

import lombok.Data;

@Data
public class PointsChangeRequest {
    private Long userId;
    private Integer points;
    private String type;
    private String referenceNo;
    private String description;
}
