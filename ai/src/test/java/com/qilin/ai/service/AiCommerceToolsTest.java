package com.qilin.ai.service;

import com.qilin.ai.feign.CouponQueryFeign;
import com.qilin.ai.feign.OrderQueryFeign;
import com.qilin.ai.feign.ProductQueryFeign;
import com.qilin.common.utils.JsonData;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AiCommerceToolsTest {

    @Test
    void orderToolsUseServerBoundUserIdentity() {
        ProductQueryFeign product = mock(ProductQueryFeign.class);
        OrderQueryFeign order = mock(OrderQueryFeign.class);
        CouponQueryFeign coupon = mock(CouponQueryFeign.class);
        when(order.orders(42L, 3, 10)).thenReturn(JsonData.ok(List.of()));
        AiCommerceTools tools = new AiCommerceTools(42L, product, order, coupon);

        tools.getMyOrders("3");

        verify(order).orders(42L, 3, 10);
    }
}
