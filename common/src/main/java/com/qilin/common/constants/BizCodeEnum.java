package com.qilin.common.constants;

import lombok.Getter;

/**
 * 全局业务状态码
 *
 * 设计思路（为什么不用 HTTP 状态码就够了？）：
 * HTTP 状态码只有 200/400/401/404/500 这么几个，粒度太粗。
 * 前端需要知道"到底哪一步错了"，才能给出准确提示，所以自己定一套 6 位业务码：
 *   11xxxx 通用 / 25xxxx 账号 / 28xxxx 商品
 *   29xxxx 购物车 / 30xxxx 订单 / 31xxxx 支付
 * 约定：200 = 成功，其它都是失败。前端只看 code，弹窗直接用 msg。
 */
public enum BizCodeEnum {

    /**
     * 通用
     */
    OPS_REPEAT(110001, "重复操作"),
    PARAM_ERROR(110002, "参数不合法"),
    SYSTEM_ERROR(110003, "系统繁忙，请稍后再试"),

    /**
     * 账号
     */
    ACCOUNT_REPEAT(250001, "账号已经存在"),
    ACCOUNT_UNREGISTER(250002, "账号不存在"),
    ACCOUNT_PWD_ERROR(250003, "账号或者密码错误"),
    MAIL_ERROR(250005, "邮箱格式错误"),
    NOT_LOGIN(250006, "未登录，请先登录"),
    TOKEN_INVALID(250008, "登录状态已失效，请重新登录"),
    ACCOUNT_LOCKED(250009, "密码错误次数过多，请10分钟后再试"),
    NO_PERMISSION(250010, "没有权限执行该操作"),

    /**
     * 商品
     */
    PRODUCT_NOT_EXIST(280001, "商品不存在"),
    PRODUCT_OFF_SHELF(280002, "商品已下架"),
    PRODUCT_STOCK_NOT_ENOUGH(280003, "商品库存不足"),
    PRODUCT_CATEGORY_NOT_EXIST(280004, "商品分类不存在"),
    PRODUCT_CATEGORY_HAS_CHILDREN(280005, "该分类下还有子分类或商品，不能删除"),
    PRODUCT_SKU_EMPTY(280006, "商品至少要有一个SKU"),
    PRODUCT_IMG_ERROR(280007, "商品图片上传失败"),
    PRODUCT_PARAM_ERROR(280008, "商品参数不完整"),

    /**
     * 购物车
     */
    CART_ITEM_NOT_EXIST(290001, "购物车里没有这件商品"),
    CART_NUM_ERROR(290002, "购买数量不合法"),
    CART_NOT_LOGIN(290003, "请先登录"),

    /**
     * 订单
     */
    ORDER_NOT_EXIST(300001, "订单不存在"),
    ORDER_STATUS_ERROR(300002, "当前订单状态不允许该操作"),
    ORDER_REPEAT_SUBMIT(300003, "请勿重复提交"),
    ORDER_ADDRESS_ERROR(300004, "收货地址不存在"),
    ORDER_PRODUCT_ERROR(300005, "商品信息有误"),
    ORDER_TIMEOUT(300009, "订单已超时，请重新下单"),

    /**
     * 支付
     */
    PAY_ORDER_NOT_EXIST(310001, "支付单不存在"),
    PAY_AMOUNT_ERROR(310002, "支付金额与订单金额不一致"),
    PAY_STATUS_ERROR(310003, "支付单状态不允许该操作"),
    PAY_SIGN_ERROR(310004, "支付签名校验失败"),
    PAY_ALREADY_PAID(310005, "该支付单已支付"),
    PAY_CHANNEL_ERROR(310006, "不支持的支付方式");


    @Getter
    private final String message;
    @Getter
    private final int code;

    /**
     * 枚举的构造器必须是 private（不写也是 private），外面不能 new
     */
    BizCodeEnum(int code, String message) {
        this.code = code;
        this.message = message;
    }

}
