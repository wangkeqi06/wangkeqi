package com.qilin.ai.service;

import com.qilin.ai.feign.ProductQueryFeign;
import com.qilin.common.utils.JsonData;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AiCommerceToolsArgumentTest {

    @Test
    void acceptsModelFriendlyStringArguments() {
        ProductQueryFeign productQuery = mock(ProductQueryFeign.class);
        when(productQuery.list(isNull(), isNull(), eq(5000.0), eq(10000.0),
                eq(1), eq(6), eq("sales_desc"), eq(3L)))
                .thenReturn(JsonData.ok(Map.of("records", List.of())));

        AiCommerceTools tools = new AiCommerceTools(1L, productQuery, null, null);
        String result = tools.searchProducts("手机", "popular", "5000元", "1万");

        assertEquals("[]", result);
    }
}
