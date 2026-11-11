CREATE TABLE brand (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(64) NOT NULL,
  logo VARCHAR(255) NULL,
  sort INT NOT NULL DEFAULT 0,
  status TINYINT NOT NULL DEFAULT 1,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_brand_name (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT IGNORE INTO brand (id, name, sort) VALUES
  (1, 'Apple', 1), (2, '华为', 2), (3, '小米', 3), (4, 'ROG', 4),
  (5, '联想', 5), (6, '戴尔', 6), (7, '索尼', 7), (8, 'JBL', 8),
  (9, '罗技', 9), (10, 'TP-LINK', 10), (11, 'Knoll', 11),
  (12, '德龙', 12), (13, '星巴克', 13), (14, 'Osprey', 14),
  (15, '迪卡侬', 15), (16, 'Ray-Ban', 16), (17, '路易威登', 17),
  (18, '巴黎世家', 18), (19, 'Nike', 19), (20, 'adidas', 20),
  (21, 'lululemon', 21), (22, '优衣库', 22), (23, '兰蔻', 23),
  (24, '雅诗兰黛', 24), (25, 'YSL', 25), (26, '戴森', 26),
  (27, '可口可乐', 27), (28, '宜家', 28), (29, '海尔', 29),
  (30, '乐高', 30), (31, '帮宝适', 31), (32, '皇家宠物食品', 32);

ALTER TABLE product ADD COLUMN brand_id BIGINT NULL AFTER category_id;
CREATE INDEX idx_product_brand ON product (brand_id);

UPDATE product SET brand_id = CASE
  WHEN name LIKE '%iPhone%' OR name LIKE '%MacBook%' OR name LIKE '%iPad%' OR name LIKE '%AirPods%' THEN 1
  WHEN name LIKE '%华为%' OR name LIKE '%Mate%' THEN 2
  WHEN name LIKE '%小米%' THEN 3
  WHEN name LIKE '%ROG%' THEN 4
  WHEN name LIKE '%拯救者%' OR name LIKE '%联想%' THEN 5
  WHEN name LIKE '%戴尔%' OR name LIKE '%Dell%' THEN 6
  WHEN name LIKE '%Sony%' OR name LIKE '%索尼%' THEN 7
  WHEN name LIKE '%JBL%' THEN 8
  WHEN name LIKE '%Logitech%' OR name LIKE '%罗技%' THEN 9
  WHEN name LIKE '%TP-LINK%' THEN 10
  WHEN name LIKE '%Knoll%' THEN 11
  WHEN name LIKE '%DeLonghi%' OR name LIKE '%德龙%' THEN 12
  WHEN name LIKE '%星巴克%' OR name LIKE '%Starbucks%' THEN 13
  WHEN name LIKE '%Osprey%' THEN 14
  WHEN name LIKE '%Decathlon%' OR name LIKE '%迪卡侬%' THEN 15
  WHEN name LIKE '%Ray-Ban%' THEN 16
  WHEN name LIKE '%Louis Vuitton%' OR name LIKE '%LV%' THEN 17
  WHEN name LIKE '%Balenciaga%' OR name LIKE '%巴黎世家%' THEN 18
  WHEN name LIKE '%Nike%' THEN 19
  WHEN name LIKE '%adidas%' THEN 20
  WHEN name LIKE '%lululemon%' THEN 21
  WHEN name LIKE '%优衣库%' OR name LIKE '%UNIQLO%' THEN 22
  WHEN name LIKE '%兰蔻%' OR name LIKE '%Lancôme%' THEN 23
  WHEN name LIKE '%雅诗兰黛%' OR name LIKE '%Estée Lauder%' THEN 24
  WHEN name LIKE '%YSL%' OR name LIKE '%圣罗兰%' THEN 25
  WHEN name LIKE '%Dyson%' OR name LIKE '%戴森%' THEN 26
  WHEN name LIKE '%Coca-Cola%' OR name LIKE '%可口可乐%' THEN 27
  WHEN name LIKE '%IKEA%' OR name LIKE '%宜家%' THEN 28
  WHEN name LIKE '%Haier%' OR name LIKE '%海尔%' THEN 29
  WHEN name LIKE '%LEGO%' OR name LIKE '%乐高%' THEN 30
  WHEN name LIKE '%Pampers%' OR name LIKE '%帮宝适%' THEN 31
  WHEN name LIKE '%Royal Canin%' OR name LIKE '%皇家%' THEN 32
  ELSE brand_id
END;

CREATE TABLE product_favorite (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  product_id BIGINT NOT NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_favorite_user_product (user_id, product_id),
  KEY idx_favorite_user_time (user_id, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE product_history (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  product_id BIGINT NOT NULL,
  view_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_history_user_product (user_id, product_id),
  KEY idx_history_user_time (user_id, view_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE product_review (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  user_name VARCHAR(64) NULL,
  product_id BIGINT NOT NULL,
  order_no VARCHAR(64) NOT NULL,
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

CREATE TABLE catalog_audit (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  operator_id BIGINT NOT NULL,
  action VARCHAR(64) NOT NULL,
  target_id BIGINT NULL,
  detail VARCHAR(500) NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_catalog_audit_time (create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
