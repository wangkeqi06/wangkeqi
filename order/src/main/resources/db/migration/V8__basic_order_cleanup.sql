DROP TABLE IF EXISTS after_sale;
DROP TABLE IF EXISTS user_notification;
DROP TABLE IF EXISTS order_compensation_task;
DROP TABLE IF EXISTS seckill_order_request;
DROP TABLE IF EXISTS product_order;
DROP TABLE IF EXISTS product_order_item;
DROP TABLE IF EXISTS undo_log;

ALTER TABLE orders
    DROP COLUMN coupon_record_id,
    DROP COLUMN activity_id,
    DROP COLUMN shipping_company,
    DROP COLUMN tracking_no,
    DROP COLUMN shipped_time,
    DROP COLUMN completed_time,
    DROP COLUMN refunded_time,
    DROP COLUMN remark,
    DROP COLUMN invoice_type,
    DROP COLUMN invoice_title,
    DROP COLUMN invoice_tax_no;
