package com.qilin.user.dto;

import lombok.Data;

/**
 * 地址新增/修改的入参（前端传什么，就用这个类接）
 *
 * 为什么实体类之外还要一个 DTO？
 * 实体类对应数据库表，字段是"表里有什么"；DTO 对应接口契约，字段是"前端能传什么"。
 * 两者混用会有安全问题：比如把 User 直接当入参，前端就能改 points、createTime。
 */
@Data
public class AddressDto {

    /** 修改时必传 */
    private Long id;

    /** 是否默认收货地址：0->否；1->是 */
    private Integer defaultStatus;

    /** 收发货人姓名 */
    private String receiveName;

    /** 收货人电话 */
    private String phone;

    /** 省/直辖市 */
    private String province;

    /** 市 */
    private String city;

    /** 区 */
    private String region;

    /** 详细地址 */
    private String detailAddress;
}
