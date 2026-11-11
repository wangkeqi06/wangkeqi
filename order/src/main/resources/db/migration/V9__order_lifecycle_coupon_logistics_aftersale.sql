ALTER TABLE orders
  ADD COLUMN trade_no VARCHAR(64) NULL AFTER user_name,
  ADD COLUMN coupon_record_id BIGINT NULL AFTER pay_amount,
  ADD COLUMN shipping_company VARCHAR(64) NULL AFTER pay_time,
  ADD COLUMN tracking_no VARCHAR(64) NULL AFTER shipping_company,
  ADD COLUMN shipped_time DATETIME NULL AFTER tracking_no,
  ADD COLUMN completed_time DATETIME NULL AFTER shipped_time,
  ADD COLUMN refunded_time DATETIME NULL AFTER completed_time,
  ADD COLUMN remark VARCHAR(255) NULL AFTER refunded_time;

CREATE UNIQUE INDEX uk_orders_user_trade ON orders (user_id, trade_no);
CREATE INDEX idx_orders_shipping ON orders (shipping_company, tracking_no);

CREATE TABLE order_status_history (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  order_no VARCHAR(64) NOT NULL,
  from_status TINYINT NULL,
  to_status TINYINT NOT NULL,
  operator_id BIGINT NULL,
  reason VARCHAR(255) NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_order_status_history (order_no, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE logistics_event (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  order_no VARCHAR(64) NOT NULL,
  event_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  description VARCHAR(255) NOT NULL,
  location VARCHAR(128) NULL,
  KEY idx_logistics_event (order_no, event_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE after_sale (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  after_sale_no VARCHAR(64) NOT NULL,
  request_id VARCHAR(64) NOT NULL,
  order_no VARCHAR(64) NOT NULL,
  user_id BIGINT NOT NULL,
  type VARCHAR(20) NOT NULL,
  reason VARCHAR(200) NOT NULL,
  description VARCHAR(1000) NULL,
  images VARCHAR(2000) NULL,
  refund_amount DECIMAL(10,2) NOT NULL,
  previous_order_status TINYINT NOT NULL,
  status TINYINT NOT NULL DEFAULT 0 COMMENT '0待审核 1已通过 2已拒绝 3已退款',
  reject_reason VARCHAR(500) NULL,
  apply_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  audit_time DATETIME NULL,
  refund_time DATETIME NULL,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_after_sale_no (after_sale_no),
  UNIQUE KEY uk_after_sale_request (user_id, request_id),
  UNIQUE KEY uk_after_sale_order_active (order_no, status),
  KEY idx_after_sale_user_time (user_id, apply_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE user_notification (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  title VARCHAR(128) NOT NULL,
  content VARCHAR(1000) NOT NULL,
  type VARCHAR(32) NOT NULL DEFAULT 'ORDER',
  read_status TINYINT NOT NULL DEFAULT 0,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_notification_user_time (user_id, read_status, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE order_compensation_task (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  order_no VARCHAR(64) NOT NULL,
  task_key VARCHAR(191) NOT NULL,
  action VARCHAR(32) NOT NULL,
  status TINYINT NOT NULL DEFAULT 0 COMMENT '0待执行 1完成 2死信',
  retry_count INT NOT NULL DEFAULT 0,
  next_retry_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  last_error VARCHAR(1000) NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_order_compensation_key (task_key),
  KEY idx_order_compensation_retry (status, next_retry_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
