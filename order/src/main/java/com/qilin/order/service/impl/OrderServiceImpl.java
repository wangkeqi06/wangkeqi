package com.qilin.order.service.impl;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson2.JSON;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.qilin.common.constants.BizCodeEnum;
import com.qilin.common.constants.Constants;
import com.qilin.common.exception.BizException;
import com.qilin.common.utils.JsonData;
import com.qilin.common.utils.LoginUserHolder;
import com.qilin.common.utils.PaySignUtil;
import com.qilin.common.vo.LoginUser;
import com.qilin.order.dao.OrderDao;
import com.qilin.order.dao.OrderItemDao;
import com.qilin.order.dto.AddressDto;
import com.qilin.order.dto.CreatePaymentDto;
import com.qilin.order.dto.CouponOrderDto;
import com.qilin.order.dto.OrderCreateDto;
import com.qilin.order.dto.OrderItemDto;
import com.qilin.order.dto.ProductInfoDto;
import com.qilin.order.dto.ProductSkuInfoDto;
import com.qilin.order.entity.Order;
import com.qilin.order.entity.OrderItem;
import com.qilin.order.feign.PaymentFeignService;
import com.qilin.order.feign.ProductFeignService;
import com.qilin.order.feign.UserFeignService;
import com.qilin.order.feign.CouponFeignService;
import com.qilin.order.feign.SeckillFeignService;
import com.qilin.order.service.OrderService;
import com.qilin.order.vo.OrderItemVo;
import com.qilin.order.vo.OrderVo;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * 基础订单流程：校验商品和地址、扣库存、创建订单、取消订单、模拟支付。
 */
@Slf4j
@Service("orderService")
public class OrderServiceImpl extends ServiceImpl<OrderDao, Order> implements OrderService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final String TRADE_KEY_PREFIX = "order:trade:";
    private static final long TRADE_KEY_MINUTES = 10;

    @Autowired
    private OrderItemDao orderItemDao;

    @Autowired
    private UserFeignService userFeignService;

    @Autowired
    private ProductFeignService productFeignService;

    @Autowired
    private PaymentFeignService paymentFeignService;

    @Autowired
    private CouponFeignService couponFeignService;

    @Autowired
    private SeckillFeignService seckillFeignService;

    @Autowired
    private RedisTemplate<String, Object> redisTemplate;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Value("${order.pay-timeout-minutes:15}")
    private long payTimeoutMinutes;

    @Value("${order.cancel-scan-limit:100}")
    private int cancelScanLimit;

    @Value("${qilin.order.callback-url:http://127.0.0.1:8002/api/order/v1/pay/notify}")
    private String callbackUrl;

    @Value("${qilin.payment.secret}")
    private String paySecret;

    @Value("${qilin.payment.channel:MOCK}")
    private String payChannel;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public OrderVo create(OrderCreateDto dto) {
        LoginUser loginUser = LoginUserHolder.get();
        if (loginUser == null || loginUser.getId() == null) {
            throw new BizException(401, "请先登录");
        }
        checkCreateDto(dto);

        Order existing = getOne(new LambdaQueryWrapper<Order>()
                .eq(Order::getUserId, loginUser.getId())
                .eq(Order::getTradeNo, dto.getTradeNo()), false);
        if (existing != null) {
            return detail(existing.getOrderNo());
        }
        String tradeKey = TRADE_KEY_PREFIX + loginUser.getId() + ":" + dto.getTradeNo();
        Boolean first = redisTemplate.opsForValue()
                .setIfAbsent(tradeKey, "1", TRADE_KEY_MINUTES, TimeUnit.MINUTES);
        if (!Boolean.TRUE.equals(first)) {
            throw new BizException(BizCodeEnum.ORDER_REPEAT_SUBMIT);
        }

        try {
            OrderVo result = doCreate(dto, loginUser);
            redisTemplate.opsForValue().set(tradeKey, result.getOrderNo(), TRADE_KEY_MINUTES, TimeUnit.MINUTES);
            return result;
        } catch (RuntimeException e) {
            redisTemplate.delete(tradeKey);
            throw e;
        }
    }

    private OrderVo doCreate(OrderCreateDto dto, LoginUser loginUser) {
        AddressDto address = toBean(
                userFeignService.addressDetail(loginUser.getId(), dto.getAddressId()), AddressDto.class);
        if (address == null) {
            throw new BizException(BizCodeEnum.ORDER_ADDRESS_ERROR);
        }

        List<OrderItem> items = new ArrayList<>();
        BigDecimal totalAmount = BigDecimal.ZERO;
        for (OrderItemDto itemDto : dto.getItems()) {
            ProductInfoDto product = toBean(
                    productFeignService.detail(itemDto.getProductId()), ProductInfoDto.class);
            if (product == null) {
                throw new BizException(BizCodeEnum.ORDER_PRODUCT_ERROR);
            }
            if (product.getStatus() == null
                    || product.getStatus() != Constants.ProductStateEnum.ON_SALE.getIndex()) {
                throw new BizException(BizCodeEnum.PRODUCT_OFF_SHELF);
            }
            ProductSkuInfoDto sku = findSku(product, itemDto.getSkuId());
            if (sku == null) {
                throw new BizException(BizCodeEnum.ORDER_PRODUCT_ERROR);
            }
            if (sku.getStock() == null || sku.getStock() < itemDto.getNum()) {
                throw new BizException(BizCodeEnum.PRODUCT_STOCK_NOT_ENOUGH);
            }
            OrderItem item = buildOrderItem(product, sku, itemDto.getNum());
            items.add(item);
            totalAmount = totalAmount.add(item.getTotalPrice());
        }
        totalAmount = totalAmount.setScale(2, RoundingMode.HALF_UP);

        BigDecimal discountAmount = BigDecimal.ZERO;
        if (dto.getCouponRecordId() != null) {
            CouponOrderDto couponRequest = new CouponOrderDto();
            couponRequest.setUserId(loginUser.getId());
            couponRequest.setCouponRecordId(dto.getCouponRecordId());
            couponRequest.setOrderAmount(totalAmount);
            couponRequest.setProductIds(items.stream().map(OrderItem::getProductId).distinct().toList());
            JsonData quote = couponFeignService.quote(couponRequest);
            checkResult(quote);
            Object quoteValue = quote.getData();
            try {
                discountAmount = new BigDecimal(String.valueOf(quoteValue)).setScale(2, RoundingMode.HALF_UP);
            } catch (NumberFormatException e) {
                throw new BizException(500, "优惠券服务返回金额格式错误");
            }
        }

        Date now = new Date();
        Order order = buildOrder(loginUser, address, totalAmount, discountAmount, dto, now);
        save(order);
        jdbcTemplate.update("""
                INSERT INTO order_status_history(order_no, from_status, to_status, operator_id, reason)
                VALUES (?, NULL, ?, ?, '创建订单')
                """, order.getOrderNo(), Constants.OrderStatusEnum.WAIT_PAY.getIndex(), loginUser.getId());
        for (OrderItem item : items) {
            item.setOrderId(order.getId());
            item.setOrderNo(order.getOrderNo());
            item.setCreateTime(now);
        }
        orderItemDao.insertBatch(items);

        List<OrderItem> lockedItems = new ArrayList<>();
        boolean couponLocked = false;
        try {
            for (OrderItem item : items) {
                checkResult(productFeignService.reduceStock(
                        item.getProductId(), item.getSkuId(), item.getNum()));
                lockedItems.add(item);
            }
            if (dto.getCouponRecordId() != null) {
                CouponOrderDto lock = new CouponOrderDto();
                lock.setUserId(loginUser.getId());
                lock.setCouponRecordId(dto.getCouponRecordId());
                lock.setOrderNo(order.getOrderNo());
                lock.setOrderAmount(totalAmount);
                lock.setProductIds(items.stream().map(OrderItem::getProductId).distinct().toList());
                checkResult(couponFeignService.lock(lock));
                couponLocked = true;
            }
        } catch (RuntimeException e) {
            rollbackStock(lockedItems);
            if (couponLocked) {
                try {
                    couponFeignService.release(order.getOrderNo());
                } catch (Exception releaseError) {
                    recordCompensation(order.getOrderNo(), "RELEASE", "release:" + order.getOrderNo(),
                            releaseError.getMessage());
                }
            }
            throw e;
        }

        OrderVo vo = toVo(order, false);
        vo.setItems(items.stream().map(this::toItemVo).collect(Collectors.toList()));
        return vo;
    }

    @Override
    public OrderVo detail(String orderNo) {
        return toVo(getOwnOrder(orderNo), true);
    }

    @Override
    public IPage<OrderVo> pageList(Integer status, Integer pageNum, Integer pageSize) {
        LoginUser loginUser = LoginUserHolder.get();
        int current = (pageNum == null || pageNum < 1) ? 1 : pageNum;
        int size = (pageSize == null || pageSize < 1) ? 10 : Math.min(pageSize, MAX_PAGE_SIZE);

        Page<Order> page = new Page<>(current, size);
        Page<Order> orderPage = page(page, new LambdaQueryWrapper<Order>()
                .eq(Order::getUserId, loginUser.getId())
                .eq(status != null, Order::getStatus, status)
                .orderByDesc(Order::getCreateTime));
        return orderPage.convert(order -> toVo(order, false));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean cancel(String orderNo) {
        Order order = getOwnOrder(orderNo);
        if (order.getStatus() == null
                || order.getStatus() != Constants.OrderStatusEnum.WAIT_PAY.getIndex()) {
            throw new BizException(BizCodeEnum.ORDER_STATUS_ERROR);
        }
        return doCancel(order);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> pay(String orderNo) {
        Order order = getOwnOrder(orderNo);
        if (order.getStatus() == null
                || order.getStatus() != Constants.OrderStatusEnum.WAIT_PAY.getIndex()) {
            throw new BizException(BizCodeEnum.ORDER_STATUS_ERROR);
        }
        if (order.getExpireTime() != null && order.getExpireTime().before(new Date())) {
            doCancel(order);
            throw new BizException(BizCodeEnum.ORDER_TIMEOUT);
        }

        CreatePaymentDto dto = new CreatePaymentDto();
        dto.setOrderNo(order.getOrderNo());
        dto.setAmount(order.getPayAmount());
        dto.setSubject("商城订单 " + order.getOrderNo());
        dto.setUserId(order.getUserId());
        dto.setNotifyUrl(callbackUrl);
        dto.setChannel(payChannel);

        JsonData response = paymentFeignService.create(dto);
        checkResult(response);
        Map<String, Object> data = toMap(response);
        Object payNo = data.get("payNo");
        if (payNo != null) {
            Order update = new Order();
            update.setId(order.getId());
            update.setPayNo(String.valueOf(payNo));
            update.setUpdateTime(new Date());
            updateById(update);
        }
        data.put("orderNo", order.getOrderNo());
        data.put("amount", order.getPayAmount());
        return data;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean payNotify(Map<String, String> params) {
        if (!PaySignUtil.verify(params, paySecret, params.get("sign"))) {
            throw new BizException(BizCodeEnum.PAY_SIGN_ERROR);
        }
        String orderNo = params.get("orderNo");
        Order order = getByOrderNo(orderNo);
        if (order == null) {
            throw new BizException(BizCodeEnum.ORDER_NOT_EXIST);
        }
        if (!"1".equals(params.get("status"))) {
            return true;
        }

        BigDecimal notifyAmount;
        try {
            notifyAmount = new BigDecimal(params.get("amount"));
        } catch (Exception e) {
            throw new BizException(BizCodeEnum.PAY_AMOUNT_ERROR);
        }
        if (order.getPayAmount() == null || order.getPayAmount().compareTo(notifyAmount) != 0) {
            throw new BizException(BizCodeEnum.PAY_AMOUNT_ERROR);
        }
        if (order.getStatus() != null
                && order.getStatus() != Constants.OrderStatusEnum.WAIT_PAY.getIndex()
                && order.getStatus() != Constants.OrderStatusEnum.CANCELED.getIndex()) {
            settleCoupon(order);
            return true;
        }
        if (order.getStatus() == null
                || order.getStatus() != Constants.OrderStatusEnum.WAIT_PAY.getIndex()) {
            throw new BizException(BizCodeEnum.ORDER_STATUS_ERROR);
        }

        boolean updated = update(new LambdaUpdateWrapper<Order>()
                .eq(Order::getId, order.getId())
                .eq(Order::getStatus, Constants.OrderStatusEnum.WAIT_PAY.getIndex())
                .set(Order::getStatus, Constants.OrderStatusEnum.PAID.getIndex())
                .set(Order::getPayTime, new Date())
                .set(Order::getPayNo, params.get("payNo"))
                .set(Order::getUpdateTime, new Date()));
        if (!updated) {
            throw new BizException(BizCodeEnum.ORDER_STATUS_ERROR);
        }
        jdbcTemplate.update("""
                INSERT INTO order_status_history(order_no, from_status, to_status, operator_id, reason)
                VALUES (?, ?, ?, NULL, '支付成功回调')
                """, order.getOrderNo(), Constants.OrderStatusEnum.WAIT_PAY.getIndex(),
                Constants.OrderStatusEnum.PAID.getIndex());
        settleCoupon(order);
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelTimeoutOrders() {
        List<Order> orders = list(new LambdaQueryWrapper<Order>()
                .eq(Order::getStatus, Constants.OrderStatusEnum.WAIT_PAY.getIndex())
                .lt(Order::getExpireTime, new Date())
                .last("limit " + cancelScanLimit));
        for (Order order : orders) {
            try {
                doCancel(order);
            } catch (Exception e) {
                log.error("取消超时订单失败 orderNo={}", order.getOrderNo(), e);
            }
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelExpired(String orderNo) {
        Order order = getByOrderNo(orderNo);
        if (order != null
                && order.getStatus() != null
                && order.getStatus() == Constants.OrderStatusEnum.WAIT_PAY.getIndex()
                && order.getExpireTime() != null
                && !order.getExpireTime().after(new Date())) {
            doCancel(order);
        }
    }

    private boolean doCancel(Order order) {
        boolean updated = update(new LambdaUpdateWrapper<Order>()
                .eq(Order::getId, order.getId())
                .eq(Order::getStatus, Constants.OrderStatusEnum.WAIT_PAY.getIndex())
                .set(Order::getStatus, Constants.OrderStatusEnum.CANCELED.getIndex())
                .set(Order::getUpdateTime, new Date()));
        if (!updated) {
            return false;
        }

        List<OrderItem> items = orderItemDao.selectList(
                new LambdaQueryWrapper<OrderItem>().eq(OrderItem::getOrderId, order.getId()));
        rollbackStock(items);
        releaseCoupon(order);
        if (order.getActivityId() != null) {
            try {
                checkResult(seckillFeignService.releaseOrder(order.getOrderNo()));
            } catch (Exception e) {
                recordCompensation(order.getOrderNo(), "SEC_RELEASE",
                        "sec-release:" + order.getOrderNo(), e.getMessage());
            }
        }
        jdbcTemplate.update("""
                INSERT INTO order_status_history(order_no, from_status, to_status, operator_id, reason)
                VALUES (?, ?, ?, NULL, '订单取消或超时')
                """, order.getOrderNo(), Constants.OrderStatusEnum.WAIT_PAY.getIndex(),
                Constants.OrderStatusEnum.CANCELED.getIndex());
        if (StrUtil.isNotBlank(order.getPayNo())) {
            try {
                paymentFeignService.close(order.getPayNo());
            } catch (Exception e) {
                log.warn("关闭支付单失败 orderNo={}, payNo={}", order.getOrderNo(), order.getPayNo(), e);
            }
        }
        return true;
    }

    private void rollbackStock(List<OrderItem> items) {
        for (OrderItem item : items) {
            try {
                checkResult(productFeignService.rollbackStock(
                        item.getProductId(), item.getSkuId(), item.getNum()));
            } catch (Exception e) {
                log.error("回补库存失败 orderNo={}, productId={}, skuId={}",
                        item.getOrderNo(), item.getProductId(), item.getSkuId(), e);
            }
        }
    }

    private void settleCoupon(Order order) {
        if (order.getCouponRecordId() == null) {
            return;
        }
        try {
            checkResult(couponFeignService.use(order.getOrderNo()));
        } catch (Exception e) {
            log.error("优惠券核销失败，已进入补偿队列 orderNo={}", order.getOrderNo(), e);
            recordCompensation(order.getOrderNo(), "USE", "use:" + order.getOrderNo(), e.getMessage());
        }
    }

    private void releaseCoupon(Order order) {
        if (order.getCouponRecordId() == null) {
            return;
        }
        try {
            checkResult(couponFeignService.release(order.getOrderNo()));
        } catch (Exception e) {
            log.error("优惠券退回失败，已进入补偿队列 orderNo={}", order.getOrderNo(), e);
            recordCompensation(order.getOrderNo(), "RELEASE", "release:" + order.getOrderNo(), e.getMessage());
        }
    }

    private void recordCompensation(String orderNo, String action, String taskKey, String error) {
        try {
            jdbcTemplate.update("""
                    INSERT IGNORE INTO order_compensation_task(order_no, task_key, action, last_error)
                    VALUES (?, ?, ?, ?)
                    """, orderNo, taskKey, action, StrUtil.maxLength(error, 1000));
        } catch (Exception e) {
            log.error("写入订单补偿任务失败 orderNo={}, action={}", orderNo, action, e);
        }
    }

    private Order getOwnOrder(String orderNo) {
        LoginUser loginUser = LoginUserHolder.get();
        if (loginUser == null || loginUser.getId() == null) {
            throw new BizException(401, "请先登录");
        }
        Order order = getByOrderNo(orderNo);
        if (order == null || !loginUser.getId().equals(order.getUserId())) {
            throw new BizException(BizCodeEnum.ORDER_NOT_EXIST);
        }
        return order;
    }

    private Order getByOrderNo(String orderNo) {
        return getOne(new LambdaQueryWrapper<Order>().eq(Order::getOrderNo, orderNo), false);
    }

    private void checkCreateDto(OrderCreateDto dto) {
        if (dto == null || StrUtil.isBlank(dto.getTradeNo()) || dto.getAddressId() == null
                || dto.getItems() == null || dto.getItems().isEmpty()) {
            throw new BizException(400, "下单参数不完整");
        }
        for (OrderItemDto item : dto.getItems()) {
            if (item.getProductId() == null || item.getSkuId() == null
                    || item.getNum() == null || item.getNum() <= 0) {
                throw new BizException(400, "下单参数不完整");
            }
        }
    }

    private ProductSkuInfoDto findSku(ProductInfoDto product, Long skuId) {
        if (product.getSkus() == null || skuId == null) {
            return null;
        }
        return product.getSkus().stream()
                .filter(sku -> skuId.equals(sku.getId()))
                .findFirst()
                .orElse(null);
    }

    private OrderItem buildOrderItem(ProductInfoDto product, ProductSkuInfoDto sku, Integer num) {
        BigDecimal price = sku.getPrice() != null
                ? sku.getPrice()
                : (product.getPrice() == null ? BigDecimal.ZERO : product.getPrice());
        OrderItem item = new OrderItem();
        item.setProductId(product.getId());
        item.setSkuId(sku.getId());
        item.setProductName(product.getName());
        item.setSkuSpecs(sku.getSpecs() == null ? null : JSON.toJSONString(sku.getSpecs()));
        item.setProductImg(product.getMainImg());
        item.setPrice(price);
        item.setNum(num);
        item.setTotalPrice(price.multiply(BigDecimal.valueOf(num))
                .setScale(2, RoundingMode.HALF_UP));
        return item;
    }

    private Order buildOrder(LoginUser loginUser, AddressDto address,
                             BigDecimal totalAmount, BigDecimal discountAmount,
                             OrderCreateDto dto, Date now) {
        Order order = new Order();
        order.setOrderNo(geneOrderNo());
        order.setUserId(loginUser.getId());
        order.setUserName(loginUser.getName());
        order.setTradeNo(dto.getTradeNo());
        order.setAddressId(address.getId());
        order.setReceiverName(address.getReceiveName());
        order.setReceiverPhone(address.getPhone());
        order.setReceiverAddress(StrUtil.nullToEmpty(address.getProvince())
                + StrUtil.nullToEmpty(address.getCity())
                + StrUtil.nullToEmpty(address.getRegion())
                + StrUtil.nullToEmpty(address.getDetailAddress()));
        order.setTotalAmount(totalAmount);
        order.setDiscountAmount(discountAmount);
        order.setPayAmount(totalAmount.subtract(discountAmount)
                .max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP));
        order.setCouponRecordId(dto.getCouponRecordId());
        order.setRemark(StrUtil.maxLength(dto.getRemark(), 255));
        order.setStatus(Constants.OrderStatusEnum.WAIT_PAY.getIndex());
        order.setCreateTime(now);
        order.setUpdateTime(now);
        order.setExpireTime(new Date(now.getTime() + payTimeoutMinutes * 60_000L));
        return order;
    }

    private OrderVo toVo(Order order, boolean withItems) {
        OrderVo vo = new OrderVo();
        BeanUtils.copyProperties(order, vo);
        if (withItems) {
            List<OrderItem> items = orderItemDao.selectList(
                    new LambdaQueryWrapper<OrderItem>().eq(OrderItem::getOrderId, order.getId()));
            vo.setItems(items.stream().map(this::toItemVo).collect(Collectors.toList()));
        }
        return vo;
    }

    private OrderItemVo toItemVo(OrderItem item) {
        OrderItemVo vo = new OrderItemVo();
        BeanUtils.copyProperties(item, vo);
        return vo;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> toMap(JsonData jsonData) {
        if (jsonData == null || jsonData.getData() == null) {
            throw new BizException(500, "远程调用返回为空");
        }
        return JSON.parseObject(JSON.toJSONString(jsonData.getData()), Map.class);
    }

    private String geneOrderNo() {
        String time = new SimpleDateFormat("yyyyMMddHHmmss").format(new Date());
        return time + String.format("%04d", ThreadLocalRandom.current().nextInt(10000));
    }

    private <T> T toBean(JsonData jsonData, Class<T> clazz) {
        if (jsonData == null || jsonData.getData() == null) {
            return null;
        }
        return JSON.parseObject(JSON.toJSONString(jsonData.getData()), clazz);
    }

    private void checkResult(JsonData jsonData) {
        if (jsonData == null) {
            throw new BizException(500, "远程调用失败");
        }
        if (jsonData.getCode() != Constants.BUSINESS_CODE_OK) {
            throw new BizException(jsonData.getCode(), jsonData.getMsg());
        }
    }
}
