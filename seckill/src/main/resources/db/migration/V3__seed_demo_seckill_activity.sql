INSERT INTO seckill_activity
  (title, product_id, sku_id, seckill_price, total_stock, available_stock,
   per_user_limit, start_time, end_time, status, create_by)
SELECT
  'iPhone 16 Pro 限时秒杀', 1, 1, 4999.00, 20, 20, 1,
  DATE_SUB(NOW(), INTERVAL 5 MINUTE), DATE_ADD(NOW(), INTERVAL 30 DAY), 2, NULL
FROM DUAL
WHERE NOT EXISTS (
  SELECT 1 FROM seckill_activity WHERE title = 'iPhone 16 Pro 限时秒杀'
);
