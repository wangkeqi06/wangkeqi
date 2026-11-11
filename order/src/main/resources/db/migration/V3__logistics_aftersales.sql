ALTER TABLE orders
  ADD COLUMN shipping_company VARCHAR(64) NULL AFTER pay_time,
  ADD COLUMN tracking_no VARCHAR(64) NULL AFTER shipping_company,
  ADD COLUMN shipped_time DATETIME NULL AFTER tracking_no,
  ADD COLUMN completed_time DATETIME NULL AFTER shipped_time,
  ADD COLUMN refunded_time DATETIME NULL AFTER completed_time,
  ADD COLUMN remark VARCHAR(255) NULL AFTER refunded_time;

CREATE INDEX idx_orders_shipping ON orders (shipping_company, tracking_no);

CREATE TABLE after_sale (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  after_sale_no VARCHAR(64) NOT NULL,
  order_no VARCHAR(64) NOT NULL,
  user_id BIGINT NOT NULL,
  type VARCHAR(20) NOT NULL,
  reason VARCHAR(200) NOT NULL,
  description VARCHAR(1000) NULL,
  images VARCHAR(2000) NULL,
  refund_amount DECIMAL(10,2) NOT NULL,
  previous_order_status TINYINT NOT NULL DEFAULT 1,
  status TINYINT NOT NULL DEFAULT 0,
  reject_reason VARCHAR(500) NULL,
  apply_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  audit_time DATETIME NULL,
  refund_time DATETIME NULL,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_after_sale_no (after_sale_no),
  KEY idx_after_sale_user_time (user_id, apply_time),
  KEY idx_after_sale_order (order_no, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

