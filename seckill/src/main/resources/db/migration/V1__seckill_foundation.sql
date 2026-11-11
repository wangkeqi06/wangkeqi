CREATE TABLE seckill_activity (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  title VARCHAR(128) NOT NULL,
  product_id BIGINT NOT NULL,
  sku_id BIGINT NOT NULL,
  seckill_price DECIMAL(10,2) NOT NULL,
  total_stock INT NOT NULL,
  available_stock INT NOT NULL,
  per_user_limit INT NOT NULL DEFAULT 1,
  start_time DATETIME NOT NULL,
  end_time DATETIME NOT NULL,
  status TINYINT NOT NULL DEFAULT 0 COMMENT '0草稿 1已预热 2进行中 3已结束 4已下架',
  create_by BIGINT NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  KEY idx_seckill_activity_time (status, start_time, end_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE seckill_request (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  request_id VARCHAR(64) NOT NULL,
  activity_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  reservation_token VARCHAR(96) NOT NULL,
  order_no VARCHAR(64) NULL,
  status TINYINT NOT NULL DEFAULT 0 COMMENT '0排队 1已建单 2失败 3已补偿',
  error_message VARCHAR(500) NULL,
  expire_time DATETIME NOT NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_seckill_request_id (request_id),
  UNIQUE KEY uk_seckill_user_activity (activity_id, user_id),
  UNIQUE KEY uk_seckill_reservation (reservation_token)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
