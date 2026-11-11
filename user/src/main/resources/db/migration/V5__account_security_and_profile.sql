ALTER TABLE user
  MODIFY COLUMN status TINYINT NOT NULL DEFAULT 1 COMMENT '1正常 0禁用';

CREATE TABLE user_profile_audit (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  operator_id BIGINT NULL,
  action VARCHAR(32) NOT NULL,
  detail VARCHAR(500) NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_profile_audit_user_time (user_id, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
