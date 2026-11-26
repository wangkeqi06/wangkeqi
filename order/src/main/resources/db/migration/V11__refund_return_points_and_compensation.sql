ALTER TABLE orders
  ADD COLUMN points_used INT NOT NULL DEFAULT 0 AFTER coupon_record_id,
  ADD COLUMN points_discount_amount DECIMAL(10,2) NOT NULL DEFAULT 0 AFTER points_used;

ALTER TABLE after_sale
  ADD COLUMN return_shipping_company VARCHAR(64) NULL AFTER images,
  ADD COLUMN return_tracking_no VARCHAR(64) NULL AFTER return_shipping_company,
  ADD COLUMN returned_time DATETIME NULL AFTER refund_time,
  ADD COLUMN inventory_restocked TINYINT NOT NULL DEFAULT 0 AFTER returned_time;

CREATE INDEX idx_after_sale_return ON after_sale (return_tracking_no);
