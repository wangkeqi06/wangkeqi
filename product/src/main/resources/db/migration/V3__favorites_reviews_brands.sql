CREATE TABLE brand (
  id BIGINT NOT NULL PRIMARY KEY,
  name VARCHAR(64) NOT NULL,
  logo VARCHAR(255) NULL,
  sort INT NOT NULL DEFAULT 0,
  status TINYINT NOT NULL DEFAULT 1,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_brand_name (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

ALTER TABLE product ADD COLUMN brand_id BIGINT NULL AFTER category_id;
CREATE INDEX idx_product_brand ON product (brand_id);

INSERT INTO brand (id, name, sort, status) VALUES
  (1, 'Apple', 1, 1),
  (2, 'HUAWEI', 2, 1),
  (3, 'Xiaomi', 3, 1),
  (4, 'ASUS', 4, 1),
  (5, 'Lenovo', 5, 1),
  (6, 'Dell', 6, 1),
  (7, 'Sony', 7, 1),
  (8, 'JBL', 8, 1),
  (9, 'Logitech', 9, 1),
  (10, 'TP-LINK', 10, 1),
  (11, 'Knoll', 11, 1),
  (12, 'DeLonghi', 12, 1),
  (13, 'Starbucks', 13, 1),
  (14, 'Osprey', 14, 1),
  (15, 'Decathlon', 15, 1),
  (16, 'Ray-Ban', 16, 1),
  (17, 'Louis Vuitton', 17, 1),
  (18, 'Balenciaga', 18, 1),
  (19, 'Nike', 19, 1),
  (20, 'adidas', 20, 1),
  (21, 'lululemon', 21, 1),
  (22, 'UNIQLO', 22, 1),
  (23, 'Lancôme', 23, 1),
  (24, 'Estée Lauder', 24, 1),
  (25, 'YSL', 25, 1),
  (26, 'Dyson', 26, 1),
  (27, 'Coca-Cola', 27, 1),
  (28, 'IKEA', 28, 1),
  (29, 'Haier', 29, 1),
  (30, 'LEGO', 30, 1),
  (31, 'Pampers', 31, 1),
  (32, 'Royal Canin', 32, 1);

UPDATE product SET brand_id = CASE id
  WHEN 1 THEN 1 WHEN 2 THEN 4 WHEN 3 THEN 1 WHEN 4 THEN 2
  WHEN 5 THEN 9 WHEN 6 THEN 6 WHEN 7 THEN 1 WHEN 8 THEN 7
  WHEN 9 THEN 8 WHEN 10 THEN 7 WHEN 11 THEN 9 WHEN 12 THEN 10
  WHEN 13 THEN 11 WHEN 14 THEN 12 WHEN 15 THEN 13 WHEN 16 THEN 14
  WHEN 17 THEN 15 WHEN 18 THEN 16 WHEN 19 THEN 2 WHEN 20 THEN 3
  WHEN 21 THEN 5 WHEN 22 THEN 1 WHEN 23 THEN 17 WHEN 24 THEN 18
  WHEN 25 THEN 19 WHEN 26 THEN 20 WHEN 27 THEN 21 WHEN 28 THEN 22
  WHEN 29 THEN 23 WHEN 30 THEN 24 WHEN 31 THEN 25 WHEN 32 THEN 26
  WHEN 33 THEN 13 WHEN 34 THEN 27 WHEN 35 THEN 28 WHEN 36 THEN 29
  WHEN 37 THEN 26 WHEN 38 THEN 30 WHEN 39 THEN 31 WHEN 40 THEN 32
  ELSE NULL
END
WHERE id BETWEEN 1 AND 40;

CREATE TABLE product_favorite (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  product_id BIGINT NOT NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_favorite_user_product (user_id, product_id),
  KEY idx_favorite_user_time (user_id, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE product_review (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  user_name VARCHAR(64) NULL,
  product_id BIGINT NOT NULL,
  order_no VARCHAR(64) NULL,
  rating TINYINT NOT NULL,
  content VARCHAR(1000) NOT NULL,
  images VARCHAR(2000) NULL,
  admin_reply VARCHAR(1000) NULL,
  status TINYINT NOT NULL DEFAULT 1,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_review_user_product_order (user_id, product_id, order_no),
  KEY idx_review_product_time (product_id, status, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

