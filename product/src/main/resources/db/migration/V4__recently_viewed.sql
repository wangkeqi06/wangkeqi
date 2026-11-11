CREATE TABLE product_history (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  product_id BIGINT NOT NULL,
  view_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_history_user_product (user_id, product_id),
  KEY idx_history_user_time (user_id, view_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
