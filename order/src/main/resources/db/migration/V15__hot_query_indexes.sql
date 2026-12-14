-- 热查询索引补齐（本轮性能优化）
--
-- 背景：线上两张表的索引只覆盖了「过滤」没覆盖「排序」，于是
--   我的订单      : WHERE user_id=? ORDER BY create_time DESC   → 只能 index(user_id) 再 filesort
--   后台订单分页  : ORDER BY create_time DESC LIMIT ? OFFSET ?   → 全表 filesort
--   订单项按单号查: WHERE order_no=?                            → 全表扫描（AI 只读查询在用）
-- 数据量小的时候看不出来，上万单之后就会明显变慢。

CREATE INDEX idx_orders_user_time ON orders (user_id, create_time);
CREATE INDEX idx_orders_create_time ON orders (create_time);
CREATE INDEX idx_order_item_order_no ON order_item (order_no);
