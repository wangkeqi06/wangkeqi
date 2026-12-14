package com.qilin.product.controller;

import com.qilin.common.annotation.AdminOnly;
import com.qilin.common.utils.JsonData;
import com.qilin.product.dto.ProductCategoryDto;
import com.qilin.product.service.ProductCategoryService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 商品分类接口
 */
@RestController
@RequestMapping("api/product/v1/category")
public class ProductCategoryController {

    private final ProductCategoryService productCategoryService;

    public ProductCategoryController(ProductCategoryService productCategoryService) {
        this.productCategoryService = productCategoryService;
    }

    /**
     * 分类树
     */
    @GetMapping("/tree")
    public JsonData tree() {
        return JsonData.ok(productCategoryService.tree());
    }

    /**
     * 新增分类
     */
    @AdminOnly
    @PostMapping("/save")
    public JsonData save(@RequestBody ProductCategoryDto dto) {
        return JsonData.ok(productCategoryService.saveCategory(dto));
    }

    /**
     * 修改分类
     */
    @AdminOnly
    @PutMapping("/update")
    public JsonData update(@RequestBody ProductCategoryDto dto) {
        productCategoryService.updateCategory(dto);
        return JsonData.ok();
    }

    /**
     * 删除分类
     */
    @AdminOnly
    @DeleteMapping("/delete/{id}")
    public JsonData delete(@PathVariable Long id) {
        productCategoryService.deleteCategory(id);
        return JsonData.ok();
    }

}
