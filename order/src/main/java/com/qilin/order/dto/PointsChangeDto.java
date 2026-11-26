package com.qilin.order.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class PointsChangeDto {
    private Long userId;
    private Integer points;
    private String type;
    private String referenceNo;
    private String description;
}
