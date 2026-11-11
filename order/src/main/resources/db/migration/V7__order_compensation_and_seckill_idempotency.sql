CREATE TABLE order_compensation_task (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  order_no VARCHAR(64) NOT NULL,
  task_key VARCHAR(191) NOT NULL,
  action VARCHAR(32) NOT NULL,
  product_id BIGINT NULL,
  sku_id BIGINT NULL,
  quantity INT NULL,
  reference VARCHAR(128) NULL,
  amount DECIMAL(10,2) NULL,
  status TINYINT NOT NULL DEFAULT 0 COMMENT '0待执行 1执行中 2完成 4死信',
  retry_count INT NOT NULL DEFAULT 0,
  next_retry_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  last_error VARCHAR(1000) NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_order_compensation_key (task_key),
  KEY idx_order_compensation_retry (status, next_retry_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE seckill_order_request (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  activity_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  order_no VARCHAR(64) NULL,
  status TINYINT NOT NULL DEFAULT 0 COMMENT '0处理中 1完成',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_seckill_request_user (activity_id, user_id),
  KEY idx_seckill_request_order (order_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
