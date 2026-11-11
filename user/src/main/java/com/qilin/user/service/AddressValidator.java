package com.qilin.user.service;

import com.qilin.common.exception.BizException;
import com.qilin.user.dto.AddressDto;

public final class AddressValidator {

    private AddressValidator() {
    }

    public static void validate(AddressDto address) {
        if (address == null) {
            throw new BizException(400, "地址信息不能为空");
        }
        String name = trim(address.getReceiveName());
        if (name.length() < 2 || name.length() > 32) {
            throw new BizException(400, "收货人姓名应为 2-32 个字符");
        }
        String phone = trim(address.getPhone());
        if (!phone.matches("^1[3-9]\\d{9}$")) {
            throw new BizException(400, "请输入有效的 11 位手机号");
        }
        assertRegion(address.getProvince(), "省份");
        assertRegion(address.getCity(), "城市");
        assertRegion(address.getRegion(), "区县");
        String detail = trim(address.getDetailAddress());
        if (detail.length() < 5 || detail.length() > 200) {
            throw new BizException(400, "详细地址应为 5-200 个字符");
        }
        if (address.getDefaultStatus() != null
                && address.getDefaultStatus() != 0 && address.getDefaultStatus() != 1) {
            throw new BizException(400, "默认地址参数不正确");
        }
    }

    private static void assertRegion(String value, String label) {
        String region = trim(value);
        if (region.isEmpty() || region.length() > 64) {
            throw new BizException(400, label + "不能为空且不能超过 64 个字符");
        }
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }
}
