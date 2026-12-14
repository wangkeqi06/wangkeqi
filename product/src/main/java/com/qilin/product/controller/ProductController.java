package com.qilin.product.controller;

import com.qilin.common.annotation.AdminOnly;
import com.qilin.common.constants.BizCodeEnum;
import com.qilin.common.exception.BizException;
import com.qilin.common.utils.JsonData;
import com.qilin.product.dto.ProductDto;
import com.qilin.product.dto.ProductQuery;
import com.qilin.product.es.ProductEsService;
import com.qilin.product.service.ProductService;
import com.qilin.product.vo.ProductDetailVo;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 商品接口
 *
 * 这一组接口分两类：
 *   前台（买家看）：/list、/detail/{id}、/category/tree
 *   后台（运营管）：/page、/save、/update、/status/{id}、/delete/{id}、/upload
 * 商品服务整体不需要登录（谁都能逛），只有购物车接口单独挂了拦截器（见 CartInterceptorConfig）。
 */
@RestController
@RequestMapping("api/product/v1")
public class ProductController {

    /**
     * 这里保留字段注入：ProductDetailErrorTest 会用 new ProductController() 构造控制器，
     * 改成构造器注入会让该测试无法实例化（注入口径不一致会破坏既有测试）。
     */
    @Autowired
    private ProductService productService;

    @Value("${qilin.internal.token}")
    private String internalToken;

    /** ES 未启用时容器中没有该 Bean。 */
    @Autowired(required = false)
    private ProductEsService productEsService;

    /**
     * 前台商品列表（只返回上架商品）
     * 支持分类、关键字、价格区间、排序、分页
     */
    @GetMapping("/list")
    public JsonData list(ProductQuery query) {
        return JsonData.ok(productService.pageList(query));
    }

    /**
     * 后台商品列表（可按状态过滤，不传就是全部）
     */
    @AdminOnly
    @GetMapping("/page")
    public JsonData page(ProductQuery query) {
        return JsonData.ok(productService.pageForAdmin(query));
    }

    /**
     * 商品详情（带 SKU 列表）
     *
     * 这个方法上有 @Cacheable，第一次查库、第二次直接读 Redis。
     */
    @GetMapping("/detail/{id}")
    public JsonData detail(@PathVariable Long id) {
        ProductDetailVo vo = productService.detail(id);
        return JsonData.ok(vo);
    }

    @AdminOnly
    @GetMapping("/admin/detail/{id}")
    public JsonData adminDetail(@PathVariable Long id) {
        return JsonData.ok(productService.adminDetail(id));
    }

    /**
     * 新增商品（含 SKU）
     *
     * @return 新商品的 id
     */
    @AdminOnly
    @PostMapping("/save")
    public JsonData save(@RequestBody ProductDto dto) {
        return JsonData.ok(productService.saveProduct(dto));
    }

    /**
     * 修改商品（含 SKU，SKU 整体覆盖）
     */
    @AdminOnly
    @PutMapping("/update")
    public JsonData update(@RequestBody ProductDto dto) {
        productService.updateProduct(dto);
        return JsonData.ok();
    }

    /**
     * 上下架：status=0 下架，status=1 上架
     */
    @AdminOnly
    @PutMapping("/status/{id}")
    public JsonData status(@PathVariable Long id, @RequestParam Integer status) {
        productService.changeStatus(id, status);
        return JsonData.ok();
    }

    /**
     * 删除商品（连带 SKU）
     */
    @AdminOnly
    @DeleteMapping("/delete/{id}")
    public JsonData delete(@PathVariable Long id) {
        productService.deleteProduct(id);
        return JsonData.ok();
    }

    /**
     * 手动全量重建 ES 商品索引（管理员）。ES 未启用或不可用时返回明确错误。
     */
    @AdminOnly
    @PostMapping("/admin/es/reindex")
    public JsonData reindexEs() {
        if (productEsService == null) {
            return JsonData.ok("ES 未启用（qilin.elasticsearch.enabled=false）");
        }
        try {
            int count = productEsService.reindexAll();
            return JsonData.ok("重建完成，共 " + count + " 条");
        } catch (Exception e) {
            throw new BizException(500, "ES 索引重建失败：" + e.getMessage());
        }
    }

    /**
     * 扣减库存，给订单服务用
     */
    @PutMapping("/internal/stock/reduce")
    public JsonData reduceStock(@RequestHeader("X-Internal-Token") String token,
                                @RequestHeader(value = "X-Operation-Key", required = false) String operationKey,
                                @RequestParam Long productId,
                                @RequestParam Long skuId,
                                @RequestParam Integer num) {
        verifyInternalToken(token);
        productService.reduceStock(productId, skuId, num, operationKey);
        return JsonData.ok();
    }

    /**
     * 回滚库存，给订单服务用
     */
    @PutMapping("/internal/stock/rollback")
    public JsonData rollbackStock(@RequestHeader("X-Internal-Token") String token,
                                  @RequestHeader(value = "X-Operation-Key", required = false) String operationKey,
                                  @RequestParam Long productId,
                                  @RequestParam Long skuId,
                                  @RequestParam Integer num) {
        verifyInternalToken(token);
        productService.rollbackStock(productId, skuId, num, operationKey);
        return JsonData.ok();
    }

    private void verifyInternalToken(String token) {
        if (token == null || !token.equals(internalToken)) {
            throw new BizException(BizCodeEnum.NO_PERMISSION);
        }
    }

}
