package com.qilin.ai.service;

import com.alibaba.fastjson2.JSON;
import com.qilin.ai.feign.CouponQueryFeign;
import com.qilin.ai.feign.OrderQueryFeign;
import com.qilin.ai.feign.ProductQueryFeign;
import com.qilin.common.utils.JsonData;
import org.springframework.ai.tool.annotation.Tool;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class AiCommerceTools {

    private static final Pattern NUMBER_PATTERN = Pattern.compile("(\\d+(?:\\.\\d+)?)");
    private static final Pattern AMOUNT_PATTERN =
            Pattern.compile("(\\d+(?:,\\d{3})*(?:\\.\\d+)?)\\s*(万|w|k|千)?");

    private final Long userId;
    private final ProductQueryFeign productQuery;
    private final OrderQueryFeign orderQuery;
    private final CouponQueryFeign couponQuery;
    private final List<Map<String, Object>> cards = Collections.synchronizedList(new ArrayList<>());

    public AiCommerceTools(Long userId,
                           ProductQueryFeign productQuery,
                           OrderQueryFeign orderQuery,
                           CouponQueryFeign couponQuery) {
        this.userId = userId;
        this.productQuery = productQuery;
        this.orderQuery = orderQuery;
        this.couponQuery = couponQuery;
    }

    @Tool(name = "searchProducts", description = "按关键词、品牌、价格区间查询真实上架商品和库存，返回商品卡片")
    public String searchProducts(String keyword, String brandId, String minPrice, String maxPrice) {
        try {
            JsonData data = productQuery.list(queryKeyword(keyword), parseId(brandId), parseAmount(minPrice),
                    parseAmount(maxPrice),
                    1, 6, "sales_desc", inferCategoryId(keyword));
            Object records = pageRecords(data);
            if (records instanceof List<?> list) {
                for (Object item : list) {
                    if (item instanceof Map<?, ?> map) {
                        addCard("product", map);
                    }
                }
            }
            return toJson(records);
        } catch (Exception e) {
            return "{\"error\":\"商品查询暂不可用\"}";
        }
    }

    @Tool(name = "getProductDetail", description = "查询一个商品的真实详情、SKU、价格和库存")
    public String getProductDetail(String productId) {
        try {
            Long id = parseId(productId);
            if (id == null) {
                return "{\"error\":\"invalid product id\"}";
            }
            JsonData data = productQuery.detail(id);
            if (data == null || data.getCode() != 200) {
                return "{\"error\":\"商品不存在或已下架\"}";
            }
            Map<String, Object> value = asMap(data.getData());
            addCard("product", value);
            return toJson(value);
        } catch (Exception e) {
            return "{\"error\":\"商品详情查询暂不可用\"}";
        }
    }

    @Tool(name = "getMyOrders", description = "查询当前登录用户自己的订单摘要，可按状态过滤")
    public String getMyOrders(String status) {
        try {
            JsonData data = orderQuery.orders(userId, parseOrderStatus(status), 10);
            Object records = data == null ? null : data.getData();
            if (records instanceof List<?> list) {
                for (Object item : list) {
                    if (item instanceof Map<?, ?> map) {
                        addCard("order", map);
                    }
                }
            }
            return toJson(records);
        } catch (Exception e) {
            return "{\"error\":\"订单查询暂不可用\"}";
        }
    }

    @Tool(name = "getOrderDetail", description = "查询当前用户自己的订单详情和商品快照")
    public String getOrderDetail(String orderNo) {
        try {
            JsonData data = orderQuery.order(userId, orderNo);
            if (data == null || data.getCode() != 200) {
                return "{\"error\":\"订单不存在或无权查看\"}";
            }
            Map<String, Object> value = asMap(data.getData());
            addCard("order", value);
            return toJson(value);
        } catch (Exception e) {
            return "{\"error\":\"订单详情查询暂不可用\"}";
        }
    }

    @Tool(name = "getShippingInfo", description = "查询当前用户自己的订单物流公司和轨迹")
    public String getShippingInfo(String orderNo) {
        try {
            JsonData data = orderQuery.logistics(userId, orderNo);
            if (data == null || data.getCode() != 200) {
                return "{\"error\":\"物流信息不存在或无权查看\"}";
            }
            return toJson(data.getData());
        } catch (Exception e) {
            return "{\"error\":\"物流查询暂不可用\"}";
        }
    }

    @Tool(name = "getMyCoupons", description = "查询当前登录用户自己的优惠券")
    public String getMyCoupons() {
        try {
            JsonData data = couponQuery.mine(userId);
            Object records = data == null ? null : data.getData();
            if (records instanceof List<?> list) {
                for (Object item : list) {
                    if (item instanceof Map<?, ?> map) {
                        addCard("coupon", map);
                    }
                }
            }
            return toJson(records);
        } catch (Exception e) {
            return "{\"error\":\"优惠券查询暂不可用\"}";
        }
    }

    @Tool(name = "getCouponCenter", description = "查询当前可领取的真实优惠券")
    public String getCouponCenter() {
        try {
            JsonData data = couponQuery.center();
            Object records = data == null ? null : data.getData();
            if (records instanceof List<?> list) {
                for (Object item : list) {
                    if (item instanceof Map<?, ?> map) {
                        addCard("coupon", map);
                    }
                }
            }
            return toJson(records);
        } catch (Exception e) {
            return "{\"error\":\"优惠券中心查询暂不可用\"}";
        }
    }

    public List<Map<String, Object>> cards() {
        synchronized (cards) {
            return new ArrayList<>(cards);
        }
    }

    private Long parseId(String value) {
        Matcher matcher = NUMBER_PATTERN.matcher(value == null ? "" : value.replace(",", ""));
        return matcher.find() ? Long.valueOf(new java.math.BigDecimal(matcher.group(1)).longValue()) : null;
    }

    private Double parseAmount(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        Matcher matcher = AMOUNT_PATTERN.matcher(value.toLowerCase(Locale.ROOT).replace("元", ""));
        if (!matcher.find()) {
            return null;
        }
        double amount = Double.parseDouble(matcher.group(1).replace(",", ""));
        String unit = matcher.group(2);
        if ("万".equals(unit) || "w".equals(unit)) {
            amount *= 10_000;
        } else if ("k".equals(unit) || "千".equals(unit)) {
            amount *= 1_000;
        }
        return amount;
    }

    private Integer parseOrderStatus(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        Long number = parseId(value);
        if (number != null) {
            return number.intValue();
        }
        return switch (value.toLowerCase(Locale.ROOT).replace(" ", "")) {
            case "pending", "unpaid", "wait_pay", "待支付" -> 0;
            case "paid", "wait_ship", "待发货", "已支付" -> 1;
            case "completed", "finished", "已完成" -> 3;
            case "shipped", "wait_receive", "已发货", "待收货" -> 4;
            default -> null;
        };
    }

    private Long inferCategoryId(String keyword) {
        if (keyword == null) {
            return null;
        }
        String value = keyword.toLowerCase(Locale.ROOT);
        if (value.contains("手机") || value.contains("iphone")) return 3L;
        if (value.contains("笔记本") || value.contains("电脑")) return 4L;
        if (value.contains("耳机") || value.contains("音频")) return 5L;
        if (value.contains("手表") || value.contains("穿戴")) return 6L;
        if (value.contains("平板") || value.contains("ipad")) return 8L;
        if (value.contains("相机") || value.contains("摄影")) return 9L;
        return null;
    }

    private String queryKeyword(String keyword) {
        if (keyword == null) {
            return null;
        }
        String value = keyword.toLowerCase(Locale.ROOT).trim();
        if (value.equals("手机") || value.equals("笔记本") || value.equals("电脑")
                || value.equals("耳机") || value.equals("手表") || value.equals("平板")
                || value.equals("相机")) {
            return null;
        }
        return keyword;
    }

    private Object pageRecords(JsonData data) {
        if (data == null || data.getData() == null) {
            return List.of();
        }
        Map<String, Object> page = asMap(data.getData());
        return page.getOrDefault("records", List.of());
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> asMap(Object value) {
        if (value == null) {
            return Map.of();
        }
        if (value instanceof Map<?, ?> map) {
            return new LinkedHashMap<>((Map<String, Object>) map);
        }
        return JSON.parseObject(JSON.toJSONString(value), Map.class);
    }

    private void addCard(String type, Map<?, ?> source) {
        Map<String, Object> card = new LinkedHashMap<>();
        card.put("type", type);
        for (Map.Entry<?, ?> entry : source.entrySet()) {
            String key = String.valueOf(entry.getKey());
            if (!key.toLowerCase().contains("phone") && !key.toLowerCase().contains("address")) {
                card.put(key, entry.getValue());
            }
        }
        cards.removeIf(existing -> String.valueOf(existing.get("type")).equals(type)
                && String.valueOf(existing.get("id")).equals(String.valueOf(card.get("id"))));
        cards.add(card);
    }

    private String toJson(Object value) {
        return JSON.toJSONString(value == null ? List.of() : value);
    }
}
