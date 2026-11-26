CREATE TABLE payment_refund (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  pay_no VARCHAR(64) NOT NULL,
  refund_no VARCHAR(64) NOT NULL,
  amount DECIMAL(10,2) NOT NULL,
  status TINYINT NOT NULL DEFAULT 1 COMMENT '0 processing, 1 succeeded, 2 failed',
  third_refund_no VARCHAR(64) NULL,
  error_message VARCHAR(500) NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_payment_refund_no (pay_no, refund_no),
  KEY idx_payment_refund_pay_no (pay_no, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT IGNORE INTO payment_refund(pay_no, refund_no, amount, status, create_time)
SELECT pay_no, refund_no, refund_amount, 1,
       COALESCE(refund_time, update_time, create_time, NOW())
FROM payment_order
WHERE refund_status <> 0 AND refund_no IS NOT NULL AND refund_amount IS NOT NULL;
