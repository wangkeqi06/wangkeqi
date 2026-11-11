package com.qilin.user.service;

import com.qilin.common.exception.BizException;
import com.qilin.user.dto.AddressDto;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AddressValidatorTest {

    @Test
    void acceptsValidMainlandAddress() {
        assertDoesNotThrow(() -> AddressValidator.validate(validAddress()));
    }

    @Test
    void rejectsInvalidPhoneAndShortDetail() {
        AddressDto phone = validAddress();
        phone.setPhone("12345");
        assertEquals(400, assertThrows(BizException.class,
                () -> AddressValidator.validate(phone)).getCode());

        AddressDto detail = validAddress();
        detail.setDetailAddress("1号");
        assertEquals(400, assertThrows(BizException.class,
                () -> AddressValidator.validate(detail)).getCode());
    }

    private AddressDto validAddress() {
        AddressDto dto = new AddressDto();
        dto.setReceiveName("王小明");
        dto.setPhone("13800138000");
        dto.setProvince("上海市");
        dto.setCity("上海市");
        dto.setRegion("浦东新区");
        dto.setDetailAddress("世纪大道 100 号 8 楼");
        dto.setDefaultStatus(1);
        return dto;
    }
}
