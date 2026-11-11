INSERT INTO product
  (id, category_id, name, subtitle, main_img, images, detail, price, original_price,
   stock, sales, status, create_time, update_time)
VALUES
  (1, 3, 'Apple iPhone 16 Pro 256GB',
   'A18 Pro 芯片 · 原色钛金属 · 4800 万像素主摄',
   '/assets/products/real/iphone16pro.jpg', '[]',
   '<p><strong>Apple iPhone 16 Pro</strong></p><p>6.3 英寸超视网膜 XDR 显示屏，A18 Pro 芯片，支持 4K 杜比视界视频拍摄。</p>',
   7999.00, 8999.00, 70, 286, 1, NOW(), NOW())
ON DUPLICATE KEY UPDATE
  category_id = 3,
  name = VALUES(name),
  subtitle = VALUES(subtitle),
  main_img = VALUES(main_img),
  images = VALUES(images),
  detail = VALUES(detail),
  price = VALUES(price),
  original_price = VALUES(original_price),
  status = 1,
  update_time = NOW();

INSERT INTO product_sku
  (id, product_id, sku_code, specs, price, stock, sales, img, create_time, update_time)
VALUES
  (1, 1, 'IP16PRO-256-BLACK',
   JSON_OBJECT('颜色', '黑色钛金属', '存储', '256GB'),
   7999.00, 40, 0, '/assets/products/real/iphone16pro.jpg', NOW(), NOW())
ON DUPLICATE KEY UPDATE
  product_id = 1,
  sku_code = VALUES(sku_code),
  specs = VALUES(specs),
  price = VALUES(price),
  stock = IF(stock = 0, VALUES(stock), stock),
  img = VALUES(img),
  update_time = NOW();
