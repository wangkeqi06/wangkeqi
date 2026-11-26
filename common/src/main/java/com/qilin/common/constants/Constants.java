package com.qilin.common.constants;

import lombok.Getter;

/**
 * 常量 + 各种枚举
 *
 * 为什么把"状态"做成枚举而不是到处写 0/1/2？
 * 因为魔法数字不可读：看到 status=2 没人知道是"已取消"还是"已完成"；
 * 而 OrderStatusEnum.CANCELED.getIndex() 一眼就懂，改起来也只需改一处。
 *
 * 数据库里存的是 index(0/1/2)，接口返回给前端的是 index，
 * code 字段是给代码里做字符串匹配用的（比如优惠券 use_state 存的就是 NEW/USED）。
 */
public class Constants {

    /** 业务成功的状态码，和 JsonData.ok() 里的 200 保持一致 */
    public static final int BUSINESS_CODE_OK = 200;

    /**
     * 订单状态
     *
     * 状态流转：WAIT_PAY -> PAID -> SHIPPED -> FINISHED，
     * 或 WAIT_PAY -> CANCELED，售后从已支付/已发货/已完成进入。
     * 一旦离开 WAIT_PAY 就不能再改（除了发货/完成这种后续状态），
     * 所以所有更新都带 status=WAIT_PAY 作为条件，防止并发下重复操作。
     */
    public enum OrderStatusEnum {
        WAIT_PAY(0, "WAIT_PAY", "待支付"),
        PAID(1, "PAID", "已支付"),
        CANCELED(2, "CANCELED", "已取消"),
        FINISHED(3, "FINISHED", "已完成"),
        SHIPPED(4, "SHIPPED", "已发货"),
        AFTER_SALE(5, "AFTER_SALE", "售后中"),
        REFUNDING(6, "REFUNDING", "退款中"),
        REFUNDED(7, "REFUNDED", "已退款"),
        RETURNING(8, "RETURNING", "退货中"),
        PARTIALLY_REFUNDED(9, "PARTIALLY_REFUNDED", "部分退款");

        @Getter
        private final int index;
        @Getter
        private final String code;
        @Getter
        private final String name;

        OrderStatusEnum(int index, String code, String name) {
            this.index = index;
            this.code = code;
            this.name = name;
        }
    }

    /**
     * 商品上下架状态
     */
    public enum UserRoleEnum {
        MEMBER(0, "MEMBER"),
        ADMIN(1, "ADMIN"),
        OPERATOR(2, "OPERATOR");

        @Getter
        private final int index;
        @Getter
        private final String code;

        UserRoleEnum(int index, String code) {
            this.index = index;
            this.code = code;
        }
    }

    public enum ProductStateEnum {
        OFF_SHELF(0, "OFF_SHELF", "下架"),
        ON_SALE(1, "ON_SALE", "上架");

        @Getter
        private final int index;
        @Getter
        private final String code;
        @Getter
        private final String name;

        ProductStateEnum(int index, String code, String name) {
            this.index = index;
            this.code = code;
            this.name = name;
        }
    }

}
