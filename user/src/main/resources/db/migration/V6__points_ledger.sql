CREATE TABLE user_points_ledger (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  change_amount INT NOT NULL,
  balance_after INT NOT NULL,
  type VARCHAR(32) NOT NULL,
  reference_no VARCHAR(64) NOT NULL,
  description VARCHAR(255) NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_points_reference (user_id, type, reference_no),
  KEY idx_points_user_time (user_id, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
