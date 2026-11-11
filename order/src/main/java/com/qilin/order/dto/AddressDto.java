package com.qilin.order.dto;

import lombok.Data;

/**
 * 用户服务返回的收货地址（下单校验用）
 */
@Data
public class AddressDto {

    private Long id;
    private Long userId;
    private String receiveName;
    private String phone;
    private String province;
    private String city;
    private String region;
    private String detailAddress;

}
