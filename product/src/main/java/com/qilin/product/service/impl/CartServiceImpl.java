package com.qilin.product.service.impl;

import com.alibaba.fastjson2.JSON;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.qilin.common.constants.BizCodeEnum;
import com.qilin.common.constants.Constants;
import com.qilin.common.exception.BizException;
import com.qilin.common.utils.LoginUserHolder;
import com.qilin.common.vo.LoginUser;
import com.qilin.product.entity.CartItem;
import com.qilin.product.entity.Product;
import com.qilin.product.entity.ProductSku;
import com.qilin.product.dao.ProductSkuDao;
import com.qilin.product.service.CartService;
import com.qilin.product.service.ProductService;
import com.qilin.product.vo.CartVo;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * 购物车服务实现
 *
 * 存储结构（Redis Hash）：
 *   key      = cart_{userId}
 *   hashKey  = productId
 *   hashValue= CartItem（商品快照 + 数量 + 勾选状态）
 */
@Service("cartService")
public class CartServiceImpl implements CartService {

    //购物车的 key 前缀，后面拼用户id
    private static final String CART_KEY_PREFIX = "cart_";
    //购物车过期时间(天)
    private static final long CART_EXPIRE_DAYS = 30;

    @Autowired
    private RedisTemplate<String, Object> redisTemplate;

    @Autowired
    private ProductService productService;

    @Autowired
    private ProductSkuDao productSkuDao;

    /**
     * 加入购物车：已存在就累加数量，同时刷新商品价格和库存快照
     */
    @Override
    public void add(Long productId, Long skuId, Integer num) {
        if (productId == null || num == null || num <= 0) {
            throw new BizException(BizCodeEnum.CART_NUM_ERROR);
        }
        Product product = productService.getById(productId);
        if (product == null) {
            throw new BizException(BizCodeEnum.PRODUCT_NOT_EXIST);
        }
        if (product.getStatus() == null
                || product.getStatus() != Constants.ProductStateEnum.ON_SALE.getIndex()) {
            throw new BizException(BizCodeEnum.PRODUCT_OFF_SHELF);
        }

        ProductSku sku = resolveSku(productId, skuId);
        if (sku == null) {
            throw new BizException(BizCodeEnum.PRODUCT_SKU_EMPTY);
        }
        String key = cartKey();
        String field = cartField(productId, sku.getId());
        CartItem item = toCartItem(redisTemplate.opsForHash().get(key, field));
        int newNum = item == null ? num : item.getNum() + num;
        if (sku.getStock() != null && newNum > sku.getStock()) {
            throw new BizException(BizCodeEnum.PRODUCT_STOCK_NOT_ENOUGH);
        }

        if (item == null) {
            item = new CartItem();
            item.setProductId(productId);
            item.setSkuId(sku.getId());
            item.setChecked(true);
            item.setInvalid(false);
            item.setSnapshotPrice(sku.getPrice());
            item.setAddTime(new Date());
        }
        //商品信息随时可能变，每次加入都刷新一遍快照
        item.setName(product.getName());
        item.setMainImg(product.getMainImg());
        item.setSkuId(sku.getId());
        item.setSpecs(sku.getSpecs());
        item.setPrice(sku.getPrice());
        item.setStock(sku.getStock());
        item.setNum(newNum);
        item.setItemKey(field);

        redisTemplate.opsForHash().put(key, field, item);
        //顺手续期，避免购物车数据永久堆积
        redisTemplate.expire(key, CART_EXPIRE_DAYS, TimeUnit.DAYS);
    }

    /**
     * 购物车列表：回查商品，标记失效商品，并算勾选件数和总价
     */
    @Override
    public CartVo list() {
        String key = cartKey();
        Map<Object, Object> entries = redisTemplate.opsForHash().entries(key);
        List<CartItem> items = new ArrayList<>();
        for (Map.Entry<Object, Object> entry : entries.entrySet()) {
            CartItem item = toCartItem(entry.getValue());
            if (item != null) {
                item.setItemKey(String.valueOf(entry.getKey()));
                items.add(item);
            }
        }

        //一次把商品全查出来，避免在循环里查库
        if (!items.isEmpty()) {
            List<Long> productIds = items.stream().map(CartItem::getProductId).collect(Collectors.toList());
            Map<Long, Product> productMap = productService.listByIds(productIds).stream()
                    .collect(Collectors.toMap(Product::getId, product -> product));
            List<Long> skuIds = items.stream().map(CartItem::getSkuId)
                    .filter(java.util.Objects::nonNull).collect(Collectors.toList());
            Map<Long, ProductSku> skuMap = skuIds.isEmpty()
                    ? java.util.Collections.emptyMap()
                    : productSkuDao.selectBatchIds(skuIds).stream()
                    .collect(Collectors.toMap(ProductSku::getId, sku -> sku));
            for (CartItem item : items) {
                Product product = productMap.get(item.getProductId());
                if (product == null) {
                    item.setInvalid(true);
                    continue;
                }
                ProductSku sku = item.getSkuId() == null ? null : skuMap.get(item.getSkuId());
                if (sku == null) {
                    sku = resolveSku(item.getProductId(), null);
                    if (sku != null) {
                        item.setSkuId(sku.getId());
                        item.setSpecs(sku.getSpecs());
                    }
                }
                item.setName(product.getName());
                item.setMainImg(product.getMainImg());
                if (sku != null) {
                    BigDecimal before = item.getSnapshotPrice() == null ? item.getPrice() : item.getSnapshotPrice();
                    item.setSnapshotPrice(before);
                    item.setPrice(sku.getPrice());
                    item.setStock(sku.getStock());
                    item.setPriceChanged(before != null && sku.getPrice() != null
                            && before.compareTo(sku.getPrice()) != 0);
                    item.setStockEnough(sku.getStock() != null
                            && item.getNum() != null && item.getNum() <= sku.getStock());
                }
                item.setInvalid(product.getStatus() == null
                        || product.getStatus() != Constants.ProductStateEnum.ON_SALE.getIndex()
                        || sku == null);
            }
        }

        //后加入的排前面
        items.sort(Comparator.comparing(CartItem::getAddTime,
                Comparator.nullsLast(Comparator.reverseOrder())));

        int totalNum = 0;
        int checkedNum = 0;
        // 金额一律用 BigDecimal：double 会出现 0.1+0.2=0.30000000000000004 这种误差，
        // 累加几十件商品后金额就对不上了
        BigDecimal totalPrice = BigDecimal.ZERO;
        for (CartItem item : items) {
            int num = item.getNum() == null ? 0 : item.getNum();
            totalNum += num;
            if (Boolean.TRUE.equals(item.getChecked()) && !Boolean.TRUE.equals(item.getInvalid())) {
                checkedNum += num;
                BigDecimal price = item.getPrice() == null ? BigDecimal.ZERO : item.getPrice();
                totalPrice = totalPrice.add(price.multiply(BigDecimal.valueOf(num)));
            }
        }

        CartVo vo = new CartVo();
        vo.setItems(items);
        vo.setTotalNum(totalNum);
        vo.setCheckedNum(checkedNum);
        // 保留 2 位小数，四舍五入
        vo.setTotalPrice(totalPrice.setScale(2, RoundingMode.HALF_UP));
        return vo;
    }

    /**
     * 修改数量
     */
    @Override
    public void updateNum(String itemKey, Integer num) {
        if (itemKey == null || itemKey.isBlank() || num == null || num <= 0) {
            throw new BizException(BizCodeEnum.CART_NUM_ERROR);
        }
        String key = cartKey();
        String field = itemKey;
        CartItem item = toCartItem(redisTemplate.opsForHash().get(key, field));
        if (item == null) {
            throw new BizException(BizCodeEnum.CART_ITEM_NOT_EXIST);
        }
        Product product = productService.getById(item.getProductId());
        if (product == null) {
            throw new BizException(BizCodeEnum.PRODUCT_NOT_EXIST);
        }
        ProductSku sku = item.getSkuId() == null ? resolveSku(item.getProductId(), null)
                : productSkuDao.selectById(item.getSkuId());
        if (sku == null) {
            throw new BizException(BizCodeEnum.PRODUCT_SKU_EMPTY);
        }
        if (sku.getStock() != null && num > sku.getStock()) {
            throw new BizException(BizCodeEnum.PRODUCT_STOCK_NOT_ENOUGH);
        }
        item.setNum(num);
        item.setStock(sku.getStock());
        item.setStockEnough(sku.getStock() == null || num <= sku.getStock());
        redisTemplate.opsForHash().put(key, field, item);
    }

    /**
     * 勾选/取消勾选
     */
    @Override
    public void updateChecked(String itemKey, Boolean checked) {
        if (itemKey == null || itemKey.isBlank()) {
            throw new BizException(BizCodeEnum.PRODUCT_PARAM_ERROR);
        }
        String key = cartKey();
        String field = itemKey;
        CartItem item = toCartItem(redisTemplate.opsForHash().get(key, field));
        if (item == null) {
            throw new BizException(BizCodeEnum.CART_ITEM_NOT_EXIST);
        }
        item.setChecked(checked == null || checked);
        redisTemplate.opsForHash().put(key, field, item);
    }

    @Override
    public void updateCheckedAll(Boolean checked) {
        String key = cartKey();
        Map<Object, Object> entries = redisTemplate.opsForHash().entries(key);
        boolean value = checked == null || checked;
        for (Map.Entry<Object, Object> entry : entries.entrySet()) {
            CartItem item = toCartItem(entry.getValue());
            if (item != null) {
                item.setChecked(value);
                redisTemplate.opsForHash().put(key, String.valueOf(entry.getKey()), item);
            }
        }
    }

    /**
     * 删除一件商品
     */
    @Override
    public void remove(String itemKey) {
        if (itemKey == null || itemKey.isBlank()) {
            throw new BizException(BizCodeEnum.PRODUCT_PARAM_ERROR);
        }
        redisTemplate.opsForHash().delete(cartKey(), itemKey);
    }

    @Override
    public void removePurchased(Long userId, Long productId, Long skuId) {
        if (userId == null || productId == null || skuId == null) {
            throw new BizException(BizCodeEnum.PRODUCT_PARAM_ERROR);
        }
        redisTemplate.opsForHash().delete(CART_KEY_PREFIX + userId,
                cartField(productId, skuId));
    }

    /**
     * 清空购物车
     */
    @Override
    public void clear() {
        redisTemplate.delete(cartKey());
    }

    /**
     * 购物车里的商品种数
     */
    @Override
    public Integer count() {
        Long size = redisTemplate.opsForHash().size(cartKey());
        return size == null ? 0 : size.intValue();
    }

    /**
     * 购物车的 key：一定要带上用户id，否则不同用户会串车
     */
    private String cartKey() {
        LoginUser loginUser = LoginUserHolder.get();
        if (loginUser == null || loginUser.getId() == null) {
            throw new BizException(BizCodeEnum.CART_NOT_LOGIN);
        }
        return CART_KEY_PREFIX + loginUser.getId();
    }

    private String cartField(Long productId, Long skuId) {
        return skuId == null ? String.valueOf(productId) : productId + ":" + skuId;
    }

    private ProductSku resolveSku(Long productId, Long skuId) {
        if (skuId != null) {
            ProductSku sku = productSkuDao.selectById(skuId);
            return sku != null && productId.equals(sku.getProductId()) ? sku : null;
        }
        List<ProductSku> skus = productSkuDao.selectList(new LambdaQueryWrapper<ProductSku>()
                .eq(ProductSku::getProductId, productId)
                .orderByAsc(ProductSku::getId));
        return skus.stream().filter(sku -> sku.getStock() != null && sku.getStock() > 0)
                .findFirst().orElse(skus.isEmpty() ? null : skus.get(0));
    }

    /**
     * Redis 里取出来的是 CartItem（序列化器带 @type），兜底再转一次
     */
    private CartItem toCartItem(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof CartItem) {
            return (CartItem) value;
        }
        return JSON.parseObject(JSON.toJSONString(value), CartItem.class);
    }

}
