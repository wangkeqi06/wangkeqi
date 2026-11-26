package com.qilin.order.service;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import com.alibaba.fastjson2.JSON;
import com.qilin.common.constants.BizCodeEnum;
import com.qilin.common.constants.Constants;
import com.qilin.common.exception.BizException;
import com.qilin.common.utils.JsonData;
import com.qilin.order.dto.AddressDto;
import com.qilin.order.dto.ProductInfoDto;
import com.qilin.order.dto.ProductSkuInfoDto;
import com.qilin.order.dto.SeckillOrderDto;
import com.qilin.order.feign.ProductFeignService;
import com.qilin.order.feign.UserFeignService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

@Slf4j
@Service
public class SeckillOrderService {

    private final JdbcTemplate jdbc;
    private final UserFeignService userFeignService;
    private final ProductFeignService productFeignService;

    public SeckillOrderService(JdbcTemplate jdbc,
                               UserFeignService userFeignService,
                               ProductFeignService productFeignService) {
        this.jdbc = jdbc;
        this.userFeignService = userFeignService;
        this.productFeignService = productFeignService;
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> create(SeckillOrderDto dto) {
        validate(dto);
        String tradeNo = tradeNo(dto);
        List<Map<String, Object>> existing = jdbc.queryForList(
                "SELECT order_no, pay_amount FROM orders WHERE user_id=? AND trade_no=?",
                dto.getUserId(), tradeNo);
        if (!existing.isEmpty()) {
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("orderNo", existing.get(0).get("order_no"));
            result.put("payAmount", existing.get(0).get("pay_amount"));
            result.put("idempotent", true);
            return result;
        }

        AddressDto address = toBean(
                userFeignService.addressDetail(dto.getUserId(), dto.getAddressId()), AddressDto.class);
        if (address == null) {
            throw new BizException(BizCodeEnum.ORDER_ADDRESS_ERROR);
        }
        ProductInfoDto product = toBean(productFeignService.detail(dto.getProductId()), ProductInfoDto.class);
        if (product == null || product.getStatus() == null || product.getStatus() != 1) {
            throw new BizException(BizCodeEnum.PRODUCT_OFF_SHELF);
        }
        ProductSkuInfoDto sku = product.getSkus() == null ? null : product.getSkus().stream()
                .filter(value -> dto.getSkuId().equals(value.getId())).findFirst().orElse(null);
        if (sku == null) {
            throw new BizException(BizCodeEnum.ORDER_PRODUCT_ERROR);
        }
        BigDecimal regularPrice = sku.getPrice() == null ? product.getPrice() : sku.getPrice();
        if (regularPrice == null || dto.getSeckillPrice().compareTo(regularPrice) > 0) {
            throw new BizException(400, "秒杀价格不能高于当前售价");
        }
        if (sku.getStock() == null || sku.getStock() < dto.getNum()) {
            throw new BizException(BizCodeEnum.PRODUCT_STOCK_NOT_ENOUGH);
        }

        String orderNo = generateOrderNo();
        BigDecimal total = regularPrice.multiply(BigDecimal.valueOf(dto.getNum()))
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal pay = dto.getSeckillPrice().multiply(BigDecimal.valueOf(dto.getNum()))
                .setScale(2, RoundingMode.HALF_UP);
        try {
            jdbc.update("""
                    INSERT INTO orders(order_no, user_id, user_name, trade_no, activity_id, address_id,
                      receiver_name, receiver_phone, receiver_address, total_amount, discount_amount,
                      pay_amount, status, expire_time, create_time, update_time)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, DATE_ADD(NOW(), INTERVAL 15 MINUTE), NOW(), NOW())
                    """, orderNo, dto.getUserId(), "秒杀用户", tradeNo, dto.getActivityId(), address.getId(),
                    address.getReceiveName(), address.getPhone(), fullAddress(address), total,
                    total.subtract(pay), pay);
        } catch (DuplicateKeyException e) {
            Long id = jdbc.queryForObject("SELECT id FROM orders WHERE user_id=? AND trade_no=?",
                    Long.class, dto.getUserId(), tradeNo);
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("orderNo", jdbc.queryForObject("SELECT order_no FROM orders WHERE id=?", String.class, id));
            result.put("payAmount", jdbc.queryForObject("SELECT pay_amount FROM orders WHERE id=?", BigDecimal.class, id));
            result.put("idempotent", true);
            return result;
        }
        Long orderId = jdbc.queryForObject("SELECT id FROM orders WHERE order_no=?", Long.class, orderNo);
        jdbc.update("""
                INSERT INTO order_item(order_id, order_no, product_id, sku_id, product_name, sku_specs,
                  product_img, price, num, total_price, create_time)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW())
                """, orderId, orderNo, product.getId(), sku.getId(), product.getName(),
                sku.getSpecs() == null ? "{}" : JSON.toJSONString(sku.getSpecs()),
                product.getMainImg(), pay, dto.getNum(), pay);
        JsonData reduced = productFeignService.reduceStock(dto.getProductId(), dto.getSkuId(),
                dto.getNum(), "seckill-order:" + tradeNo + ":" + dto.getSkuId());
        if (reduced == null || reduced.getCode() != Constants.BUSINESS_CODE_OK) {
            throw new BizException(BizCodeEnum.PRODUCT_STOCK_NOT_ENOUGH);
        }
        jdbc.update("""
                INSERT INTO order_status_history(order_no, from_status, to_status, operator_id, reason)
                VALUES (?, NULL, 0, ?, '秒杀活动创建订单')
                """, orderNo, dto.getUserId());
        jdbc.update("INSERT INTO user_notification(user_id, title, content) VALUES (?, ?, ?)",
                dto.getUserId(), "秒杀订单已创建", "订单 " + orderNo + " 已创建，请及时支付。");
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("orderNo", orderNo);
        result.put("payAmount", pay);
        result.put("idempotent", false);
        return result;
    }

    private void validate(SeckillOrderDto dto) {
        if (dto == null || dto.getUserId() == null || dto.getActivityId() == null
                || dto.getRequestId() == null || dto.getRequestId().isBlank()
                || dto.getRequestId().length() > 64
                || dto.getAddressId() == null || dto.getProductId() == null || dto.getSkuId() == null
                || dto.getNum() == null || dto.getNum() != 1
                || dto.getSeckillPrice() == null || dto.getSeckillPrice().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BizException(400, "秒杀订单参数不合法");
        }
    }

    static String tradeNo(SeckillOrderDto dto) {
        String digest = DigestUtil.sha256Hex(dto.getRequestId()).substring(0, 32);
        return "SK:" + dto.getActivityId() + ":" + digest;
    }

    private String fullAddress(AddressDto address) {
        return StrUtil.nullToEmpty(address.getProvince()) + StrUtil.nullToEmpty(address.getCity())
                + StrUtil.nullToEmpty(address.getRegion()) + StrUtil.nullToEmpty(address.getDetailAddress());
    }

    private String generateOrderNo() {
        return "S" + new SimpleDateFormat("yyyyMMddHHmmss").format(new Date())
                + String.format("%04d", ThreadLocalRandom.current().nextInt(10000));
    }

    private <T> T toBean(JsonData data, Class<T> type) {
        if (data == null || data.getData() == null) {
            return null;
        }
        return JSON.parseObject(JSON.toJSONString(data.getData()), type);
    }
}
