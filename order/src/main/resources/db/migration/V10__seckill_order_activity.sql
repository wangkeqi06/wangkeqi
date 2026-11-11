ALTER TABLE orders ADD COLUMN activity_id BIGINT NULL AFTER coupon_record_id;
CREATE INDEX idx_orders_activity ON orders (activity_id);
