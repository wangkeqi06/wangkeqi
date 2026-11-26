CREATE TABLE stock_operation (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  operation_key VARCHAR(191) NOT NULL,
  operation_type VARCHAR(32) NOT NULL,
  product_id BIGINT NOT NULL,
  sku_id BIGINT NOT NULL,
  quantity INT NOT NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_stock_operation_key (operation_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
