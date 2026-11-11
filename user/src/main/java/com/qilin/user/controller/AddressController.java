package com.qilin.user.controller;


import com.qilin.common.utils.JsonData;
import com.qilin.common.constants.BizCodeEnum;
import com.qilin.common.exception.BizException;
import com.qilin.user.dto.AddressDto;
import com.qilin.user.service.AddressService;
import com.qilin.user.vo.AddressVo;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.beans.factory.annotation.Value;

import java.util.List;

/**
 * 收货地址接口
 *
 * 路径统一成 api/user/v1/address/**，和其它接口保持一致（都带 api 前缀 + 版本号）。
 * 这一组接口全部需要登录：用户只能看/改自己的地址，
 * "是谁"这个信息不需要前端传，直接取 token 里的 id（LoginUserHolder）。
 */
@RestController
@RequestMapping("api/user/v1/address")
public class AddressController {

    @Autowired
    private AddressService addressService;

    @Value("${qilin.internal.token}")
    private String internalToken;

    /**
     * 新增收货地址
     */
    @PostMapping("/add")
    public JsonData add(@RequestBody AddressDto addressDto) {
        AddressVo add = addressService.add(addressDto);
        if (add == null || add.getId() == null) {
            return JsonData.error(500, "保存失败");
        }
        return JsonData.ok(add.getId());
    }

    /**
     * 修改收货地址
     */
    @PutMapping("/update")
    public JsonData update(@RequestBody AddressDto addressDto) {
        if (addressDto.getId() == null) {
            return JsonData.error(400, "地址id不能为空");
        }
        boolean ok = addressService.updateAddress(addressDto);
        return ok ? JsonData.ok() : JsonData.error(500, "修改失败");
    }

    /**
     * 查询当前登录用户的全部地址
     */
    @GetMapping("/list")
    public JsonData list() {
        return JsonData.ok(addressService.listByLoginUser());
    }

    /**
     * 查询地址详情（下单时订单服务会通过 Feign 调这个接口）
     */
    @GetMapping("/detail/{id}")
    public JsonData detail(@PathVariable Long id) {
        AddressVo addressVo = addressService.detail(id);
        if (addressVo == null) {
            return JsonData.error(500, "地址不存在");
        }
        return JsonData.ok(addressVo);
    }

    @GetMapping("/internal/detail/{id}")
    public JsonData internalDetail(@RequestHeader("X-Internal-Token") String token,
                                   @RequestHeader("X-User-Id") Long userId,
                                   @PathVariable Long id) {
        if (token == null || !token.equals(internalToken)) {
            throw new BizException(BizCodeEnum.NO_PERMISSION);
        }
        AddressVo addressVo = addressService.detailForUser(id, userId);
        if (addressVo == null) {
            return JsonData.error(404, "地址不存在");
        }
        return JsonData.ok(addressVo);
    }

    /**
     * 删除数据
     */
    @DeleteMapping("/delete")
    public JsonData delete(@RequestParam("idList") List<Long> idList) {
        return JsonData.ok(addressService.removeByIds(idList));
    }
}
