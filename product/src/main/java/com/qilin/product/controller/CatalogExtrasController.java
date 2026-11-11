package com.qilin.product.controller;

import com.qilin.common.annotation.AdminOnly;
import com.qilin.common.constants.BizCodeEnum;
import com.qilin.common.constants.Constants;
import com.qilin.common.exception.BizException;
import com.qilin.common.utils.JsonData;
import com.qilin.common.utils.LoginUserHolder;
import com.qilin.common.vo.LoginUser;
import com.qilin.product.dto.ReviewCreateRequest;
import com.qilin.product.feign.OrderFeignService;
import com.qilin.product.service.ImageStorageService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("api/product/v1")
public class CatalogExtrasController {

    private final JdbcTemplate jdbcTemplate;
    private final ImageStorageService imageStorageService;
    private final OrderFeignService orderFeignService;

    public CatalogExtrasController(JdbcTemplate jdbcTemplate,
                                   ImageStorageService imageStorageService,
                                   OrderFeignService orderFeignService) {
        this.jdbcTemplate = jdbcTemplate;
        this.imageStorageService = imageStorageService;
        this.orderFeignService = orderFeignService;
    }

    @GetMapping("/brands")
    public JsonData brands() {
        return JsonData.ok(jdbcTemplate.queryForList(
                "SELECT id, name, logo, sort FROM brand WHERE status=1 ORDER BY sort, id"));
    }

    @PostMapping("/favorites/{productId}")
    public JsonData favorite(@PathVariable Long productId) {
        Long userId = currentUserId();
        assertOnSale(productId);
        jdbcTemplate.update("INSERT IGNORE INTO product_favorite(user_id, product_id) VALUES (?, ?)",
                userId, productId);
        return JsonData.ok();
    }

    @DeleteMapping("/favorites/{productId}")
    public JsonData unfavorite(@PathVariable Long productId) {
        jdbcTemplate.update("DELETE FROM product_favorite WHERE user_id=? AND product_id=?",
                currentUserId(), productId);
        return JsonData.ok();
    }

    @GetMapping("/favorites")
    public JsonData favorites() {
        return JsonData.ok(jdbcTemplate.queryForList("""
                SELECT p.id, p.name, p.subtitle, p.main_img AS mainImg, p.price,
                       p.original_price AS originalPrice, p.stock, p.sales, f.create_time AS favoriteTime
                FROM product_favorite f JOIN product p ON p.id=f.product_id
                WHERE f.user_id=? AND p.status=1
                ORDER BY f.create_time DESC
                """, currentUserId()));
    }

    @PostMapping("/history/{productId}")
    public JsonData recordHistory(@PathVariable Long productId) {
        assertOnSale(productId);
        jdbcTemplate.update("""
                INSERT INTO product_history(user_id, product_id) VALUES (?, ?)
                ON DUPLICATE KEY UPDATE view_time=NOW()
                """, currentUserId(), productId);
        return JsonData.ok();
    }

    @GetMapping("/history")
    public JsonData history() {
        return JsonData.ok(jdbcTemplate.queryForList("""
                SELECT p.id, p.name, p.main_img AS mainImg, p.price, p.stock, h.view_time AS viewTime
                FROM product_history h JOIN product p ON p.id=h.product_id
                WHERE h.user_id=? AND p.status=1
                ORDER BY h.view_time DESC LIMIT 100
                """, currentUserId()));
    }

    @DeleteMapping("/history")
    public JsonData clearHistory() {
        jdbcTemplate.update("DELETE FROM product_history WHERE user_id=?", currentUserId());
        return JsonData.ok();
    }

    @GetMapping("/reviews/product/{productId}")
    public JsonData productReviews(@PathVariable Long productId,
                                   @RequestParam(defaultValue = "1") Integer pageNum,
                                   @RequestParam(defaultValue = "10") Integer pageSize) {
        int current = Math.max(1, pageNum);
        int size = Math.min(50, Math.max(1, pageSize));
        Integer total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM product_review WHERE product_id=? AND status=1",
                Integer.class, productId);
        List<Map<String, Object>> records = jdbcTemplate.queryForList("""
                SELECT id, user_name AS userName, rating, content, images,
                       admin_reply AS adminReply, create_time AS createTime
                FROM product_review
                WHERE product_id=? AND status=1
                ORDER BY create_time DESC LIMIT ? OFFSET ?
                """, productId, size, (current - 1) * size);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("records", records);
        data.put("total", total == null ? 0 : total);
        data.put("pageNum", current);
        data.put("pageSize", size);
        return JsonData.ok(data);
    }

    @PostMapping("/reviews/create")
    public JsonData createReview(@RequestBody ReviewCreateRequest request) {
        validateReview(request);
        LoginUser user = currentUser();
        JsonData eligible = orderFeignService.reviewEligibility(
                user.getId(), request.getOrderNo(), request.getProductId());
        if (eligible == null || eligible.getCode() != Constants.BUSINESS_CODE_OK) {
            throw new BizException(403, "该订单暂不可评价");
        }
        try {
            jdbcTemplate.update("""
                    INSERT INTO product_review(user_id, user_name, product_id, order_no, rating, content, images)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """, user.getId(), user.getName(), request.getProductId(), request.getOrderNo(),
                    request.getRating(), request.getContent().trim(), toJson(request.getImages()));
        } catch (DuplicateKeyException e) {
            throw new BizException(409, "该订单商品已评价");
        }
        return JsonData.ok();
    }

    @AdminOnly
    @PutMapping("/reviews/{reviewId}/reply")
    public JsonData replyReview(@PathVariable Long reviewId, @RequestParam String reply) {
        if (reply == null || reply.isBlank() || reply.length() > 1000) {
            throw new BizException(400, "回复内容应为 1-1000 个字符");
        }
        int updated = jdbcTemplate.update(
                "UPDATE product_review SET admin_reply=? WHERE id=?", reply.trim(), reviewId);
        return updated > 0 ? JsonData.ok() : JsonData.error(404, "评价不存在");
    }

    @AdminOnly
    @GetMapping("/admin/low-stock")
    public JsonData lowStock(@RequestParam(defaultValue = "10") Integer threshold) {
        return JsonData.ok(jdbcTemplate.queryForList("""
                SELECT s.id AS skuId, s.product_id AS productId, p.name, s.sku_code AS skuCode,
                       s.stock, s.price
                FROM product_sku s JOIN product p ON p.id=s.product_id
                WHERE s.deleted=0 AND s.stock<=?
                ORDER BY s.stock, s.id LIMIT 200
                """, Math.max(0, threshold)));
    }

    @AdminOnly
    @PostMapping("/admin/upload")
    public JsonData upload(@RequestParam("file") MultipartFile file) {
        return JsonData.ok(Map.of("url", imageStorageService.upload(file)));
    }

    @AdminOnly
    @PostMapping("/admin/brands")
    public JsonData createBrand(@RequestParam String name,
                                @RequestParam(required = false) String logo,
                                @RequestParam(defaultValue = "0") Integer sort) {
        String value = validateBrandName(name);
        try {
            jdbcTemplate.update("INSERT INTO brand(name, logo, sort, status) VALUES (?, ?, ?, 1)",
                    value, logo, Math.max(0, sort));
        } catch (DuplicateKeyException e) {
            throw new BizException(409, "品牌已存在");
        }
        return JsonData.ok();
    }

    @AdminOnly
    @PutMapping("/admin/brands/{id}/status")
    public JsonData brandStatus(@PathVariable Long id, @RequestParam Integer status) {
        if (status != 0 && status != 1) {
            throw new BizException(400, "品牌状态不正确");
        }
        return jdbcTemplate.update("UPDATE brand SET status=? WHERE id=?", status, id) > 0
                ? JsonData.ok() : JsonData.error(404, "品牌不存在");
    }

    private void validateReview(ReviewCreateRequest request) {
        if (request == null || request.getProductId() == null
                || request.getOrderNo() == null || request.getOrderNo().isBlank()
                || request.getRating() == null || request.getRating() < 1 || request.getRating() > 5
                || request.getContent() == null || request.getContent().trim().length() < 2
                || request.getContent().trim().length() > 1000) {
            throw new BizException(400, "评分应为 1-5，评价内容应为 2-1000 个字符");
        }
        if (request.getImages() != null && request.getImages().size() > 6) {
            throw new BizException(400, "最多上传 6 张评价图片");
        }
    }

    private String validateBrandName(String name) {
        String value = name == null ? "" : name.trim();
        if (value.isEmpty() || value.length() > 64) {
            throw new BizException(400, "品牌名称应为 1-64 个字符");
        }
        return value;
    }

    private String toJson(List<String> values) {
        if (values == null || values.isEmpty()) {
            return "[]";
        }
        return values.stream().filter(value -> value != null && !value.isBlank())
                .limit(6).map(value -> "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"")
                .reduce((left, right) -> left + "," + right).map(value -> "[" + value + "]").orElse("[]");
    }

    private void assertOnSale(Long productId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM product WHERE id=? AND status=1", Integer.class, productId);
        if (count == null || count == 0) {
            throw new BizException(BizCodeEnum.PRODUCT_NOT_EXIST);
        }
    }

    private LoginUser currentUser() {
        LoginUser user = LoginUserHolder.get();
        if (user == null || user.getId() == null) {
            throw new BizException(BizCodeEnum.NOT_LOGIN);
        }
        return user;
    }

    private Long currentUserId() {
        return currentUser().getId();
    }
}
