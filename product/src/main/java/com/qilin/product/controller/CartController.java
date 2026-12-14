package com.qilin.product.controller;

import com.qilin.common.utils.JsonData;
import com.qilin.common.constants.BizCodeEnum;
import com.qilin.common.exception.BizException;
import com.qilin.product.service.CartService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * 购物车接口
 *
 * 需要登录：CartInterceptorConfig 只对 /api/product/v1/cart/** 挂登录拦截器
 */
@RestController
@RequestMapping("api/product/v1/cart")
public class CartController {

    private final CartService cartService;
    private final String internalToken;

    public CartController(CartService cartService,
                          @Value("${qilin.internal.token}") String internalToken) {
        this.cartService = cartService;
        this.internalToken = internalToken;
    }

    /**
     * 加入购物车
     */
    @PostMapping("/add")
    public JsonData add(@RequestParam Long productId,
                        @RequestParam(required = false) Long skuId,
                        @RequestParam(defaultValue = "1") Integer num) {
        cartService.add(productId, skuId, num);
        return JsonData.ok();
    }

    /**
     * 购物车列表（带勾选件数和总价）
     */
    @GetMapping("/list")
    public JsonData list() {
        return JsonData.ok(cartService.list());
    }

    /**
     * 修改数量
     */
    @PutMapping("/num")
    public JsonData updateNum(@RequestParam String itemKey, @RequestParam Integer num) {
        cartService.updateNum(itemKey, num);
        return JsonData.ok();
    }

    /**
     * 勾选/取消勾选
     */
    @PutMapping("/checked")
    public JsonData updateChecked(@RequestParam String itemKey,
                                  @RequestParam(defaultValue = "true") Boolean checked) {
        cartService.updateChecked(itemKey, checked);
        return JsonData.ok();
    }

    @PutMapping("/checked/all")
    public JsonData updateCheckedAll(@RequestParam(defaultValue = "true") Boolean checked) {
        cartService.updateCheckedAll(checked);
        return JsonData.ok();
    }

    /**
     * 删除一件商品
     */
    @DeleteMapping("/remove")
    public JsonData remove(@RequestParam String itemKey) {
        cartService.remove(itemKey);
        return JsonData.ok();
    }

    /**
     * 清空购物车
     */
    @DeleteMapping("/clear")
    public JsonData clear() {
        cartService.clear();
        return JsonData.ok();
    }

    /**
     * 购物车商品种数（角标用）
     */
    @GetMapping("/count")
    public JsonData count() {
        return JsonData.ok(cartService.count());
    }

    @PostMapping("/internal/remove-purchased")
    public JsonData removePurchased(@RequestHeader("X-Internal-Token") String token,
                                    @RequestParam Long userId,
                                    @RequestParam Long productId,
                                    @RequestParam Long skuId) {
        if (token == null || !token.equals(internalToken)) {
            throw new BizException(BizCodeEnum.NO_PERMISSION);
        }
        cartService.removePurchased(userId, productId, skuId);
        return JsonData.ok();
    }

}
