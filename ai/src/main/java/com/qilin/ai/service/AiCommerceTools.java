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

public class AiCommerceTools {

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
    public String searchProducts(String keyword, Long brandId, Double minPrice, Double maxPrice) {
        try {
            JsonData data = productQuery.list(keyword, brandId, minPrice, maxPrice,
                    1, 6, "sales_desc");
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
    public String getProductDetail(Long productId) {
        try {
            JsonData data = productQuery.detail(productId);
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
    public String getMyOrders(Integer status) {
        try {
            JsonData data = orderQuery.orders(userId, status, 10);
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
