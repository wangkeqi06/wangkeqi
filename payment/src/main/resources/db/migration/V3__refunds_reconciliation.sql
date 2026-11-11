ALTER TABLE payment_order
  ADD COLUMN refund_status TINYINT NOT NULL DEFAULT 0 AFTER status,
  ADD COLUMN refund_no VARCHAR(64) NULL AFTER refund_status,
  ADD COLUMN refund_amount DECIMAL(10,2) NULL AFTER refund_no,
  ADD COLUMN refund_time DATETIME NULL AFTER refund_amount,
  ADD COLUMN refund_error VARCHAR(500) NULL AFTER refund_time,
  ADD COLUMN reconcile_count INT NOT NULL DEFAULT 0 AFTER refund_error,
  ADD COLUMN last_reconcile_time DATETIME NULL AFTER reconcile_count;

CREATE INDEX idx_payment_refund ON payment_order (refund_status, refund_time);
CREATE INDEX idx_payment_reconcile ON payment_order (channel, status, create_time);

