CREATE TABLE coupon_template (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(128) NOT NULL,
  type VARCHAR(32) NOT NULL,
  threshold_amount DECIMAL(10,2) NOT NULL DEFAULT 0,
  discount_amount DECIMAL(10,2) NULL,
  discount_rate DECIMAL(5,2) NULL,
  scope_type VARCHAR(32) NOT NULL DEFAULT 'ALL',
  category_id BIGINT NULL,
  product_ids TEXT NULL,
  start_time DATETIME NOT NULL,
  end_time DATETIME NOT NULL,
  total_quantity INT NOT NULL,
  claimed_quantity INT NOT NULL DEFAULT 0,
  per_user_limit INT NOT NULL DEFAULT 1,
  status TINYINT NOT NULL DEFAULT 1,
  create_by BIGINT NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  KEY idx_coupon_template_status_time (status, start_time, end_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE coupon_user (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  coupon_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  status TINYINT NOT NULL DEFAULT 0 COMMENT '0未使用 1已锁定 2已使用 3已退回',
  order_no VARCHAR(64) NULL,
  lock_time DATETIME NULL,
  use_time DATETIME NULL,
  expire_time DATETIME NOT NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  KEY idx_coupon_user (user_id, status, expire_time),
  KEY idx_coupon_order (order_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE coupon_operation (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  operation_key VARCHAR(191) NOT NULL,
  operation_type VARCHAR(32) NOT NULL,
  coupon_record_id BIGINT NULL,
  order_no VARCHAR(64) NULL,
  result VARCHAR(255) NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_coupon_operation_key (operation_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
