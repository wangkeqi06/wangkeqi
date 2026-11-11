ALTER TABLE orders
  ADD COLUMN invoice_type VARCHAR(20) NULL AFTER remark,
  ADD COLUMN invoice_title VARCHAR(128) NULL AFTER invoice_type,
  ADD COLUMN invoice_tax_no VARCHAR(64) NULL AFTER invoice_title;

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
