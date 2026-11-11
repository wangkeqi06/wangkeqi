ALTER TABLE orders
    ADD COLUMN activity_id BIGINT NULL AFTER user_name,
    ADD INDEX idx_orders_activity_id (activity_id);
