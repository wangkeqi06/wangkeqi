ALTER TABLE product_sku
  ADD COLUMN deleted TINYINT NOT NULL DEFAULT 0 AFTER update_time,
  ADD INDEX idx_sku_product_active (product_id, deleted);
