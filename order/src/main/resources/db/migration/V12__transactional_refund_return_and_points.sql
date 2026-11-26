ALTER TABLE orders
  ADD COLUMN refunded_amount DECIMAL(10,2) NOT NULL DEFAULT 0 AFTER pay_amount;

UPDATE orders o
SET refunded_amount=(
  SELECT COALESCE(SUM(a.refund_amount),0) FROM after_sale a
  WHERE a.order_no=o.order_no AND a.status=3
)
WHERE o.status IN (7,9);

ALTER TABLE after_sale
  ADD COLUMN refund_no VARCHAR(64) NULL AFTER after_sale_no,
  ADD COLUMN active_order_no VARCHAR(64) GENERATED ALWAYS AS (
    CASE WHEN status IN (0, 1, 4, 5) THEN order_no ELSE NULL END
  ) STORED,
  ADD UNIQUE KEY uk_after_sale_active_order (active_order_no);

ALTER TABLE after_sale
  DROP INDEX uk_after_sale_order_active;

CREATE TABLE after_sale_item (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  after_sale_id BIGINT NOT NULL,
  order_item_id BIGINT NOT NULL,
  product_id BIGINT NOT NULL,
  sku_id BIGINT NOT NULL,
  quantity INT NOT NULL,
  inventory_restocked TINYINT NOT NULL DEFAULT 0,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_after_sale_item (after_sale_id, order_item_id),
  KEY idx_after_sale_item_order_item (order_item_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE INDEX idx_after_sale_refund_no ON after_sale (refund_no);
