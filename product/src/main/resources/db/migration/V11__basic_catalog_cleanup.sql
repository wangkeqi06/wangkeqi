DROP TABLE IF EXISTS product_favorite;
DROP TABLE IF EXISTS product_review;
DROP TABLE IF EXISTS product_history;
DROP TABLE IF EXISTS stock_rollback_log;
DROP TABLE IF EXISTS brand;
DROP TABLE IF EXISTS banner;
DROP TABLE IF EXISTS product_task;
DROP TABLE IF EXISTS sys_dict_data;
DROP TABLE IF EXISTS sys_dict_type;
DROP TABLE IF EXISTS undo_log;

ALTER TABLE product
    DROP INDEX idx_product_brand,
    DROP COLUMN brand_id;
