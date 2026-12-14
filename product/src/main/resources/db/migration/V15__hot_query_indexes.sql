-- 商品列表热查询索引（本轮性能优化）
--
-- 商品列表是访问量最大的接口，三种排序都在线上用：
--   默认        : WHERE status=1 ORDER BY create_time DESC
--   价格排序    : WHERE status=1 ORDER BY price ASC/DESC
--   销量排序    : WHERE status=1 ORDER BY sales DESC   （AI 导购候选也是这个）
-- 原来只有 index(status)，排序一律走 filesort。这里按「过滤列 + 排序列」补组合索引，
-- 让 MySQL 能直接按索引顺序扫描，省掉排序这一步。

CREATE INDEX idx_product_status_time ON product (status, create_time);
CREATE INDEX idx_product_status_price ON product (status, price);
CREATE INDEX idx_product_status_sales ON product (status, sales);
