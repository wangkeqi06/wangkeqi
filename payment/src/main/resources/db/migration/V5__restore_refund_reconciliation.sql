ALTER TABLE payment_order
  ADD COLUMN refund_status TINYINT NOT NULL DEFAULT 0 AFTER status,
  ADD COLUMN refund_no VARCHAR(64) NULL AFTER refund_status,
  ADD COLUMN refund_amount DECIMAL(10,2) NULL AFTER refund_no,
  ADD COLUMN refund_time DATETIME NULL AFTER refund_amount,
  ADD COLUMN refund_error VARCHAR(500) NULL AFTER refund_time,
  ADD COLUMN reconcile_count INT NOT NULL DEFAULT 0 AFTER refund_error,
  ADD COLUMN last_reconcile_time DATETIME NULL AFTER reconcile_count,
  ADD COLUMN third_trade_no VARCHAR(64) NULL AFTER last_reconcile_time;

CREATE INDEX idx_payment_refund ON payment_order (refund_status, refund_time);
CREATE INDEX idx_payment_reconcile ON payment_order (channel, status, create_time);

CREATE TABLE payment_reconcile_log (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  pay_no VARCHAR(64) NOT NULL,
  channel VARCHAR(32) NOT NULL,
  local_status TINYINT NOT NULL,
  remote_status VARCHAR(32) NULL,
  result VARCHAR(255) NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_payment_reconcile_pay (pay_no, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
