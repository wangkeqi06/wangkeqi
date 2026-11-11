package com.qilin.product;

import com.qilin.common.exception.BizException;
import com.qilin.product.config.ProductExceptionHandler;
import com.qilin.product.controller.ProductController;
import com.qilin.product.service.ProductService;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static com.qilin.common.constants.BizCodeEnum.PRODUCT_NOT_EXIST;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ProductDetailErrorTest {

    @Test
    void missingProductUsesBusinessErrorInsteadOfGeneric500() throws Exception {
        ProductService productService = mock(ProductService.class);
        when(productService.detail(2L)).thenThrow(new BizException(PRODUCT_NOT_EXIST));

        ProductController controller = new ProductController();
        ReflectionTestUtils.setField(controller, "productService", productService);
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new ProductExceptionHandler())
                .build();

        mockMvc.perform(get("/api/product/v1/detail/2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(PRODUCT_NOT_EXIST.getCode()));
    }
}
